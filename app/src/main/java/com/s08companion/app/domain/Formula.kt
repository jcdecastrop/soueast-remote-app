package com.s08companion.app.domain

/**
 * Fórmulas para convertir los bytes de un DID (modo 22) en un valor, al estilo de las apps de
 * diagnóstico: `A`, `B`, `C`... son los bytes de la respuesta (después del DID).
 *
 * Soporta números (decimales o `0x1F`), `+ - * /`, paréntesis, menos unario y funciones:
 * - `S8(x)`: x como entero con signo de 8 bits.
 * - `S16(hi, lo)`: dos bytes como entero con signo de 16 bits.
 * - `U16(hi, lo)`: dos bytes sin signo (igual que `hi*256+lo`).
 * - `BIT(x, n)`: el bit n de x (0 o 1).
 *
 * Ejemplos: `(A*256+B)/10` (voltaje), `S16(C,D)/10` (corriente con signo), `A-40` (temperatura).
 */
class Formula private constructor(val source: String, private val root: Node) {

    fun eval(bytes: ByteArray): Double = root.eval(bytes)

    /** Cantidad de bytes que usa la fórmula (la letra más alta + 1). */
    val bytesNeeded: Int = maxLetter(root) + 1

    private sealed interface Node {
        fun eval(b: ByteArray): Double
    }

    private class Num(val v: Double) : Node {
        override fun eval(b: ByteArray) = v
    }

    private class Byte(val index: Int) : Node {
        override fun eval(b: ByteArray): Double {
            if (index >= b.size) throw FormulaException("Faltan bytes: la fórmula usa ${'A' + index} y la respuesta tiene ${b.size}")
            return (b[index].toInt() and 0xFF).toDouble()
        }
    }

    private class Bin(val op: Char, val l: Node, val r: Node) : Node {
        override fun eval(b: ByteArray): Double {
            val x = l.eval(b)
            val y = r.eval(b)
            return when (op) {
                '+' -> x + y
                '-' -> x - y
                '*' -> x * y
                '/' -> if (y == 0.0) throw FormulaException("División entre cero") else x / y
                else -> error(op)
            }
        }
    }

    private class Neg(val n: Node) : Node {
        override fun eval(b: ByteArray) = -n.eval(b)
    }

    private class Fn(val name: String, val args: List<Node>) : Node {
        override fun eval(b: ByteArray): Double {
            val v = args.map { it.eval(b).toLong() }
            return when (name) {
                "S8" -> v[0].toByte().toDouble()
                "S16" -> (((v[0] and 0xFF) shl 8) or (v[1] and 0xFF)).toShort().toDouble()
                "U16" -> (((v[0] and 0xFF) shl 8) or (v[1] and 0xFF)).toDouble()
                "BIT" -> ((v[0] shr v[1].toInt()) and 1).toDouble()
                else -> throw FormulaException("Función desconocida: $name")
            }
        }
    }

    companion object {
        private val arity = mapOf("S8" to 1, "S16" to 2, "U16" to 2, "BIT" to 2)

        fun parse(text: String): Formula = Formula(text, Parser(text.uppercase().replace(" ", "")).parseAll())

        fun tryParse(text: String): Result<Formula> = runCatching { parse(text) }

        private fun maxLetter(n: Node): Int = when (n) {
            is Byte -> n.index
            is Bin -> maxOf(maxLetter(n.l), maxLetter(n.r))
            is Neg -> maxLetter(n.n)
            is Fn -> n.args.maxOfOrNull { maxLetter(it) } ?: -1
            is Num -> -1
        }
    }

    private class Parser(val s: String) {
        var i = 0

        fun parseAll(): Node {
            if (s.isEmpty()) throw FormulaException("Fórmula vacía")
            val n = expr()
            if (i != s.length) throw FormulaException("Sobra '${s.substring(i)}'")
            return n
        }

        fun expr(): Node {
            var n = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                n = Bin(op, n, term())
            }
            return n
        }

        fun term(): Node {
            var n = unary()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]
                n = Bin(op, n, unary())
            }
            return n
        }

        fun unary(): Node = if (i < s.length && s[i] == '-') { i++; Neg(unary()) } else primary()

        fun primary(): Node {
            if (i >= s.length) throw FormulaException("La fórmula termina antes de tiempo")
            val c = s[i]
            return when {
                c == '(' -> {
                    i++
                    val n = expr()
                    expect(')')
                    n
                }
                s.startsWith("0X", i) -> {
                    i += 2
                    val start = i
                    while (i < s.length && s[i].isHex()) i++
                    if (start == i) throw FormulaException("Número hexadecimal vacío")
                    Num(s.substring(start, i).toLong(16).toDouble())
                }
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                    Num(s.substring(start, i).toDoubleOrNull() ?: throw FormulaException("Número inválido"))
                }
                c.isLetter() -> {
                    val start = i
                    while (i < s.length && s[i].isLetterOrDigit()) i++
                    val word = s.substring(start, i)
                    if (word.length == 1 && word[0] in 'A'..'H') {
                        Byte(word[0] - 'A')
                    } else {
                        val n = arity[word] ?: throw FormulaException("No entiendo '$word'")
                        expect('(')
                        val args = mutableListOf(expr())
                        while (i < s.length && s[i] == ',') { i++; args += expr() }
                        expect(')')
                        if (args.size != n) throw FormulaException("$word necesita $n valor(es)")
                        Fn(word, args)
                    }
                }
                else -> throw FormulaException("Carácter inesperado '$c'")
            }
        }

        fun expect(c: Char) {
            if (i >= s.length || s[i] != c) throw FormulaException("Falta '$c'")
            i++
        }

        private fun Char.isHex() = isDigit() || this in 'A'..'F'
    }
}

class FormulaException(message: String) : IllegalArgumentException(message)
