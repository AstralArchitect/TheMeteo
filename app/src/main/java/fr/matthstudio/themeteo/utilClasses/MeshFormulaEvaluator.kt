/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import fr.matthstudio.themeteo.CDNVariableMesh
import java.util.Base64
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class MeshLookupResult(
    val pointIndex: Long,
    val isHighRes: Boolean
)

/**
 * Evaluateur compile pour le maillage variable IFS 0.1° / 0.5° (et son DSL `lookup_program`).
 *
 * Parite stricte avec `TheMeteoBackend/src/utils/variable_mesh_0p1.py` :
 * - Decompactage bitset little/big-endian supportant `bits_per_tile >= 1`
 * - Calcul prefix-sum des offsets de tuiles avec verification de `total_points`
 * - Compilation AST avec slots d'environnement entiers (zero allocation Map/String par lookup)
 * - Modulo euclidien (Python `%`), division entiere `//`, court-circuit ternaire `?:`,
 *   et `round` symetrique half-away-from-zero (`RoundingUtils.round`).
 */
class CompiledVariableMesh(val descriptor: CDNVariableMesh) {

    private val nTilesLat: Int = descriptor.nTilesLat
    private val nTilesLon: Int = descriptor.nTilesLon
    private val nTiles: Int = nTilesLat * nTilesLon
    private val bitsPerTile: Int = descriptor.bitsPerTile.coerceAtLeast(1)
    private val tileTiers: ByteArray = ByteArray(nTiles)
    private val tileOffsets: IntArray = IntArray(nTiles)
    val computedTotalPoints: Int

    private val compiledProgram: CompiledProgram?

    init {
        require(nTilesLat > 0 && nTilesLon > 0) {
            "Invalid variable mesh tile grid: ${nTilesLat}x${nTilesLon}"
        }
        val rawBytes = Base64.getDecoder().decode(descriptor.tileMaskBitsetB64)
        val requiredBits = nTiles.toLong() * bitsPerTile.toLong()
        val requiredBytes = ((requiredBits + 7L) / 8L).toInt()
        require(rawBytes.size >= requiredBytes) {
            "Variable mesh bitset too short: expected at least $requiredBytes bytes, got ${rawBytes.size}"
        }

        val isLittle = !descriptor.tileMaskBitorder.equals("big", ignoreCase = true)
        if (bitsPerTile == 1) {
            for (tid in 0 until nTiles) {
                val byteIdx = tid ushr 3
                val shift = if (isLittle) (tid and 7) else (7 - (tid and 7))
                tileTiers[tid] = ((rawBytes[byteIdx].toInt() ushr shift) and 1).toByte()
            }
        } else {
            for (tid in 0 until nTiles) {
                var tier = 0
                val baseBit = tid * bitsPerTile
                for (k in 0 until bitsPerTile) {
                    val bitPos = baseBit + k
                    val byteIdx = bitPos ushr 3
                    val shift = if (isLittle) (bitPos and 7) else (7 - (bitPos and 7))
                    val bit = (rawBytes[byteIdx].toInt() ushr shift) and 1
                    tier = if (isLittle) (tier or (bit shl k)) else ((tier shl 1) or bit)
                }
                tileTiers[tid] = tier.toByte()
            }
        }

        val tiers = descriptor.tierPointsPerTile
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(descriptor.lrPointsPerTile, descriptor.hrPointsPerTile)
        var acc = 0
        for (tid in 0 until nTiles) {
            tileOffsets[tid] = acc
            val tierIdx = (tileTiers[tid].toInt() and 0xFF).coerceIn(0, tiers.lastIndex)
            acc += tiers[tierIdx]
        }
        if (descriptor.totalPoints > 0 && acc != descriptor.totalPoints) {
            throw IllegalArgumentException(
                "Variable mesh total_points mismatch: expected ${descriptor.totalPoints}, got $acc"
            )
        }
        computedTotalPoints = acc

        val program = descriptor.lookupProgram
        compiledProgram = if (!program.isNullOrBlank()) {
            ProgramCompiler(program, this).compile()
        } else {
            null
        }
    }

    private fun tileTier(tid: Int): Int {
        return if (tid in 0 until nTiles) tileTiers[tid].toInt() and 0xFF else 0
    }

    private fun tileOffset(tid: Int): Int {
        return if (tid in 0 until nTiles) tileOffsets[tid] else 0
    }

    fun lookup(lat: Double, lon: Double): MeshLookupResult {
        val prog = compiledProgram
        return if (prog != null) {
            prog.execute(lat, lon)
        } else {
            lookupDirect(lat, lon)
        }
    }

    /**
     * Port exact de `lookup_point_index` (variable_mesh_0p1.py) utilise en fallback
     * lorsqu'aucun `lookup_program` n'est fourni.
     */
    fun lookupDirect(lat: Double, lon: Double): MeshLookupResult {
        val latC = lat.coerceIn(-89.99, 89.99)
        val lonW = floorMod(lon + 180.0, 360.0) - 180.0

        val nGy = nTilesLat * 10
        val nGx = nTilesLon * 10
        val gy = ((90.0 - latC) * 10.0).roundToInt().coerceIn(0, nGy - 1)
        val gx = floorModInt(((lonW + 180.0) * 10.0).roundToInt(), nGx)
        val tyHr = gy / 10
        val txHr = gx / 10
        val tidHr = tyHr * nTilesLon + txHr

        if (tileTier(tidHr) > 0) {
            val dy = gy % 10
            val dx = gx % 10
            val baseOff = tileOffset(tidHr)
            return MeshLookupResult((baseOff + dy * 10 + dx).toLong(), true)
        }

        val ty = floor(90.0 - latC).toInt().coerceIn(0, nTilesLat - 1)
        val tx = floor(lonW + 180.0).toInt().coerceIn(0, nTilesLon - 1)
        val tid = ty * nTilesLon + tx
        val baseOff = tileOffset(tid)
        val isHr = tileTier(tid) > 0

        val latInTile = (90.0 - latC) - ty
        val lonInTile = (lonW + 180.0) - tx

        val localIdx = if (isHr) {
            val dy = (latInTile * 10.0).roundToInt().coerceIn(0, 9)
            val dx = (lonInTile * 10.0).roundToInt().coerceIn(0, 9)
            dy * 10 + dx
        } else {
            val iy = if (latInTile < 0.5) 0 else 1
            val ix = if (lonInTile < 0.5) 0 else 1
            iy * 2 + ix
        }

        val maxIdx = (computedTotalPoints - 1).coerceAtLeast(0).toLong()
        return MeshLookupResult((baseOff + localIdx).toLong().coerceIn(0L, maxIdx), isHr)
    }

    private interface Expr {
        fun eval(env: DoubleArray): Double
    }

    private class Stmt(val targetSlot: Int, val expr: Expr)

    private class CompiledProgram(
        private val stmts: Array<Stmt>,
        private val slotCount: Int,
        private val latSlot: Int,
        private val lonSlot: Int,
        private val idxSlot: Int,
        private val isHrSlot: Int,
        private val initValues: DoubleArray,
        private val maxPointIndex: Long
    ) {
        fun execute(lat: Double, lon: Double): MeshLookupResult {
            val env = initValues.copyOf(slotCount)
            env[latSlot] = lat
            env[lonSlot] = lon
            var lastVal = 0.0
            for (stmt in stmts) {
                val v = stmt.expr.eval(env)
                lastVal = v
                if (stmt.targetSlot >= 0) {
                    env[stmt.targetSlot] = v
                }
            }
            val rawIdx = if (idxSlot >= 0) env[idxSlot] else lastVal
            val clampedIdx = rawIdx.toLong().coerceIn(0L, maxPointIndex)
            val isHr = if (isHrSlot >= 0) env[isHrSlot] != 0.0 else false
            return MeshLookupResult(clampedIdx, isHr)
        }
    }

    private enum class TokenKind { NUM, ID, OP }
    private class Token(val kind: TokenKind, val text: String)

    private class ProgramCompiler(
        private val program: String,
        private val mesh: CompiledVariableMesh
    ) {
        private val slotMap = HashMap<String, Int>()
        private val initList = ArrayList<Double>()

        private fun getOrCreateSlot(name: String, defaultValue: Double = 0.0): Int {
            return slotMap.getOrPut(name) {
                val id = initList.size
                initList.add(defaultValue)
                id
            }
        }

        private fun getExistingSlot(name: String): Int {
            return slotMap[name] ?: throw IllegalArgumentException("Unknown variable in lookup_program: $name")
        }

        fun compile(): CompiledProgram {
            val desc = mesh.descriptor
            val latSlot = getOrCreateSlot("lat", 0.0)
            val lonSlot = getOrCreateSlot("lon", 0.0)
            getOrCreateSlot("n_tiles_lat", desc.nTilesLat.toDouble())
            getOrCreateSlot("n_tiles_lon", desc.nTilesLon.toDouble())
            getOrCreateSlot("tile_deg", desc.tileDeg)
            getOrCreateSlot("hr_step_deg", desc.hrStepDeg)
            getOrCreateSlot("lr_step_deg", desc.lrStepDeg)
            getOrCreateSlot("origin_lat", desc.originLat)
            getOrCreateSlot("origin_lon", desc.originLon)

            val stmts = ArrayList<Stmt>()
            val parts = program.split(';')
            for (raw in parts) {
                val stmt = raw.trim()
                if (stmt.isEmpty()) continue
                val assignMatch = ASSIGN_REGEX.matchEntire(stmt)
                if (assignMatch != null) {
                    val varName = assignMatch.groupValues[1]
                    val rhs = assignMatch.groupValues[2]
                    val expr = ExprParser(tokenize(rhs), this, mesh).parse()
                    val slot = getOrCreateSlot(varName, 0.0)
                    stmts.add(Stmt(slot, expr))
                } else {
                    val expr = ExprParser(tokenize(stmt), this, mesh).parse()
                    stmts.add(Stmt(-1, expr))
                }
            }

            val idxSlot = slotMap["idx"] ?: -1
            val isHrSlot = slotMap["is_hr"] ?: -1
            val maxIdx = (mesh.computedTotalPoints - 1).coerceAtLeast(0).toLong()
            return CompiledProgram(
                stmts = stmts.toTypedArray(),
                slotCount = initList.size,
                latSlot = latSlot,
                lonSlot = lonSlot,
                idxSlot = idxSlot,
                isHrSlot = isHrSlot,
                initValues = initList.toDoubleArray(),
                maxPointIndex = maxIdx
            )
        }

        private class ExprParser(
            private val tokens: List<Token>,
            private val compiler: ProgramCompiler,
            private val mesh: CompiledVariableMesh
        ) {
            private var pos = 0

            private fun peek(): Token? = if (pos < tokens.size) tokens[pos] else null

            private fun consume(expectedOp: String? = null): Token {
                val tok = peek()
                    ?: throw IllegalArgumentException("Unexpected end of lookup_program expression (expected $expectedOp)")
                if (expectedOp != null && tok.text != expectedOp) {
                    throw IllegalArgumentException("Expected '$expectedOp' in lookup_program, got '${tok.text}'")
                }
                pos++
                return tok
            }

            fun parse(): Expr {
                val expr = parseTernary()
                if (peek() != null) {
                    throw IllegalArgumentException("Unexpected trailing token in lookup_program: '${peek()?.text}'")
                }
                return expr
            }

            private fun parseTernary(): Expr {
                val cond = parseOr()
                val next = peek()
                if (next != null && next.kind == TokenKind.OP && next.text == "?") {
                    consume("?")
                    val thenExpr = parseTernary()
                    consume(":")
                    val elseExpr = parseTernary()
                    return object : Expr {
                        override fun eval(env: DoubleArray): Double {
                            return if (cond.eval(env) != 0.0) thenExpr.eval(env) else elseExpr.eval(env)
                        }
                    }
                }
                return cond
            }

            private fun parseOr(): Expr {
                var left = parseAnd()
                while (peek()?.kind == TokenKind.OP && peek()?.text == "||") {
                    consume("||")
                    val right = parseAnd()
                    val l = left
                    left = object : Expr {
                        override fun eval(env: DoubleArray): Double {
                            return if (l.eval(env) != 0.0 || right.eval(env) != 0.0) 1.0 else 0.0
                        }
                    }
                }
                return left
            }

            private fun parseAnd(): Expr {
                var left = parseEq()
                while (peek()?.kind == TokenKind.OP && peek()?.text == "&&") {
                    consume("&&")
                    val right = parseEq()
                    val l = left
                    left = object : Expr {
                        override fun eval(env: DoubleArray): Double {
                            return if (l.eval(env) != 0.0 && right.eval(env) != 0.0) 1.0 else 0.0
                        }
                    }
                }
                return left
            }

            private fun parseEq(): Expr {
                var left = parseRel()
                while (peek()?.kind == TokenKind.OP && (peek()?.text == "==" || peek()?.text == "!=")) {
                    val op = consume().text
                    val right = parseRel()
                    val l = left
                    left = if (op == "==") {
                        object : Expr {
                            override fun eval(env: DoubleArray): Double = if (l.eval(env) == right.eval(env)) 1.0 else 0.0
                        }
                    } else {
                        object : Expr {
                            override fun eval(env: DoubleArray): Double = if (l.eval(env) != right.eval(env)) 1.0 else 0.0
                        }
                    }
                }
                return left
            }

            private fun parseRel(): Expr {
                var left = parseAdd()
                while (peek()?.kind == TokenKind.OP && peek()?.text in REL_OPS) {
                    val op = consume().text
                    val right = parseAdd()
                    val l = left
                    left = when (op) {
                        "<" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = if (l.eval(env) < right.eval(env)) 1.0 else 0.0
                        }
                        "<=" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = if (l.eval(env) <= right.eval(env)) 1.0 else 0.0
                        }
                        ">" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = if (l.eval(env) > right.eval(env)) 1.0 else 0.0
                        }
                        else -> object : Expr {
                            override fun eval(env: DoubleArray): Double = if (l.eval(env) >= right.eval(env)) 1.0 else 0.0
                        }
                    }
                }
                return left
            }

            private fun parseAdd(): Expr {
                var left = parseMul()
                while (peek()?.kind == TokenKind.OP && (peek()?.text == "+" || peek()?.text == "-")) {
                    val op = consume().text
                    val right = parseMul()
                    val l = left
                    left = if (op == "+") {
                        object : Expr {
                            override fun eval(env: DoubleArray): Double = l.eval(env) + right.eval(env)
                        }
                    } else {
                        object : Expr {
                            override fun eval(env: DoubleArray): Double = l.eval(env) - right.eval(env)
                        }
                    }
                }
                return left
            }

            private fun parseMul(): Expr {
                var left = parseUnary()
                while (peek()?.kind == TokenKind.OP && peek()?.text in MUL_OPS) {
                    val op = consume().text
                    val right = parseUnary()
                    val l = left
                    left = when (op) {
                        "*" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = l.eval(env) * right.eval(env)
                        }
                        "/" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = l.eval(env) / right.eval(env)
                        }
                        "//" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = floor(l.eval(env) / right.eval(env))
                        }
                        else -> object : Expr {
                            override fun eval(env: DoubleArray): Double = floorMod(l.eval(env), right.eval(env))
                        }
                    }
                }
                return left
            }

            private fun parseUnary(): Expr {
                val tok = peek()
                if (tok != null && tok.kind == TokenKind.OP && (tok.text == "-" || tok.text == "+" || tok.text == "!")) {
                    val op = consume().text
                    val operand = parseUnary()
                    return when (op) {
                        "-" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = -operand.eval(env)
                        }
                        "!" -> object : Expr {
                            override fun eval(env: DoubleArray): Double = if (operand.eval(env) == 0.0) 1.0 else 0.0
                        }
                        else -> operand
                    }
                }
                return parsePrimary()
            }

            private fun parsePrimary(): Expr {
                val tok = peek() ?: throw IllegalArgumentException("Unexpected end of expression in lookup_program")
                if (tok.kind == TokenKind.NUM) {
                    consume()
                    val literal = tok.text.toDouble()
                    return object : Expr {
                        override fun eval(env: DoubleArray): Double = literal
                    }
                }
                if (tok.kind == TokenKind.OP && tok.text == "(") {
                    consume("(")
                    val inner = parseTernary()
                    consume(")")
                    return inner
                }
                if (tok.kind == TokenKind.ID) {
                    val name = consume().text
                    val after = peek()
                    if (after != null && after.kind == TokenKind.OP && after.text == "(") {
                        consume("(")
                        val args = ArrayList<Expr>()
                        if (!(peek()?.kind == TokenKind.OP && peek()?.text == ")")) {
                            args.add(parseTernary())
                            while (peek()?.kind == TokenKind.OP && peek()?.text == ",") {
                                consume(",")
                                args.add(parseTernary())
                            }
                        }
                        consume(")")
                        return compileCall(name, args)
                    }
                    val slot = compiler.getExistingSlot(name)
                    return object : Expr {
                        override fun eval(env: DoubleArray): Double = env[slot]
                    }
                }
                throw IllegalArgumentException("Unexpected token in lookup_program: '${tok.text}'")
            }

            private fun compileCall(name: String, args: List<Expr>): Expr {
                return when (name) {
                    "floor" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = floor(a0.eval(env)) }
                    }
                    "ceil" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = ceil(a0.eval(env)) }
                    }
                    "round" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = round(a0.eval(env)) }
                    }
                    "round_even" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = Math.rint(a0.eval(env)) }
                    }
                    "clamp" -> {
                        requireArgCount(name, args, 3)
                        val x = args[0]; val lo = args[1]; val hi = args[2]
                        object : Expr {
                            override fun eval(env: DoubleArray): Double = min(hi.eval(env), max(lo.eval(env), x.eval(env)))
                        }
                    }
                    "min" -> {
                        require(args.isNotEmpty()) { "min() requires at least 1 argument" }
                        val arr = args.toTypedArray()
                        object : Expr {
                            override fun eval(env: DoubleArray): Double {
                                var res = arr[0].eval(env)
                                for (i in 1 until arr.size) {
                                    res = min(res, arr[i].eval(env))
                                }
                                return res
                            }
                        }
                    }
                    "max" -> {
                        require(args.isNotEmpty()) { "max() requires at least 1 argument" }
                        val arr = args.toTypedArray()
                        object : Expr {
                            override fun eval(env: DoubleArray): Double {
                                var res = arr[0].eval(env)
                                for (i in 1 until arr.size) {
                                    res = max(res, arr[i].eval(env))
                                }
                                return res
                            }
                        }
                    }
                    "abs" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = abs(a0.eval(env)) }
                    }
                    "sqrt" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = sqrt(a0.eval(env)) }
                    }
                    "sin" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = sin(a0.eval(env)) }
                    }
                    "cos" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = cos(a0.eval(env)) }
                    }
                    "rad" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = Math.toRadians(a0.eval(env)) }
                    }
                    "mod" -> {
                        requireArgCount(name, args, 2)
                        val a0 = args[0]; val a1 = args[1]
                        object : Expr { override fun eval(env: DoubleArray): Double = floorMod(a0.eval(env), a1.eval(env)) }
                    }
                    "tile_tier" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = mesh.tileTier(a0.eval(env).toInt()).toDouble() }
                    }
                    "is_hr" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = if (mesh.tileTier(a0.eval(env).toInt()) > 0) 1.0 else 0.0 }
                    }
                    "tile_offset" -> {
                        requireArgCount(name, args, 1)
                        val a0 = args[0]
                        object : Expr { override fun eval(env: DoubleArray): Double = mesh.tileOffset(a0.eval(env).toInt()).toDouble() }
                    }
                    else -> throw IllegalArgumentException("Unknown function in lookup_program: $name")
                }
            }

            private fun requireArgCount(name: String, args: List<Expr>, expected: Int) {
                require(args.size == expected) { "$name() expects $expected argument(s), got ${args.size}" }
            }
        }
    }

    companion object {
        private val ASSIGN_REGEX = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s*=(?!=)\\s*(.+)$")
        private val TOKEN_REGEX = Regex(
            "\\s*(?:((?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?)|([A-Za-z_][A-Za-z0-9_]*)|(//|==|!=|<=|>=|&&|\\|\\||[+\\-*/%()?:,<>!]))"
        )
        private val REL_OPS = setOf("<", "<=", ">", ">=")
        private val MUL_OPS = setOf("*", "/", "//", "%")

        private fun tokenize(expr: String): List<Token> {
            val tokens = ArrayList<Token>()
            var pos = 0
            while (pos < expr.length) {
                if (expr[pos].isWhitespace()) {
                    pos++
                    continue
                }
                val match = TOKEN_REGEX.matchAt(expr, pos)
                    ?: throw IllegalArgumentException("Invalid token in lookup_program at pos $pos: '${expr.substring(pos)}'")
                pos = match.range.last + 1
                val num = match.groups[1]?.value
                val id = match.groups[2]?.value
                val op = match.groups[3]?.value
                when {
                    num != null -> tokens.add(Token(TokenKind.NUM, num))
                    id != null -> tokens.add(Token(TokenKind.ID, id))
                    op != null -> tokens.add(Token(TokenKind.OP, op))
                }
            }
            return tokens
        }

        internal fun floorMod(a: Double, b: Double): Double {
            val r = a % b
            return when {
                r == 0.0 -> 0.0
                (r < 0.0) != (b < 0.0) -> r + b
                else -> r
            }
        }

        private fun floorModInt(a: Int, b: Int): Int {
            val r = a % b
            return if (r < 0) r + b else r
        }
    }
}

object MeshFormulaEvaluator {
    private const val MAX_CACHE_ENTRIES = 4

    private val cache = object : LinkedHashMap<CDNVariableMesh, CompiledVariableMesh>(
        MAX_CACHE_ENTRIES,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CDNVariableMesh, CompiledVariableMesh>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    @Synchronized
    fun compile(mesh: CDNVariableMesh): CompiledVariableMesh {
        return cache[mesh] ?: CompiledVariableMesh(mesh).also { cache[mesh] = it }
    }

    fun lookup(lat: Double, lon: Double, mesh: CDNVariableMesh): MeshLookupResult {
        return compile(mesh).lookup(lat, lon)
    }
}
