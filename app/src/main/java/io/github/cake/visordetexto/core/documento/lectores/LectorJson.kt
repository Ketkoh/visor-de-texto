package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import java.io.InputStream

/**
 * Lector de JSON: valida con un tokenizador propio y produce un [BloqueCodigo] con el texto
 * formateado a 2 espacios. Números y cadenas se copian tal cual, con sus escapes originales.
 */
class LectorJson : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.JSON)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val texto = when (val r = leerTexto(entrada, limites)) {
            is ResultadoTexto.Fallo -> return r.error
            is ResultadoTexto.Texto -> r.texto
        }
        val analizador = Analizador(texto, limites.maxProfundidad)
        return try {
            val salida = analizador.formatear()
            ResultadoLectura.Exito(
                Documento(Metadatos(FormatoDocumento.JSON), listOf(BloqueCodigo(salida, "json")), emptyList()),
            )
        } catch (e: ErrorJson) {
            ResultadoLectura.Error(e.codigo, e.message ?: "JSON no válido")
        } catch (e: StackOverflowError) {
            ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "anidamiento demasiado profundo")
        }
    }

    private class ErrorJson(val codigo: CodigoError, detalle: String) : Exception(detalle)

    private class Analizador(val s: String, val maxProfundidad: Int) {
        var pos = 0
        val sb = StringBuilder()

        fun formatear(): String {
            saltarEspacios()
            if (pos >= s.length) invalido("se esperaba un valor")
            valor(0)
            saltarEspacios()
            if (pos < s.length) invalido("texto inesperado después del valor")
            return sb.toString()
        }

        fun invalido(motivo: String): Nothing =
            throw ErrorJson(CodigoError.DANADO, "posición $pos: $motivo")

        fun saltarEspacios() {
            while (pos < s.length && (s[pos] == ' ' || s[pos] == '\t' || s[pos] == '\n' || s[pos] == '\r')) pos++
        }

        fun sangria(nivel: Int) {
            sb.append('\n')
            repeat(nivel) { sb.append("  ") }
        }

        fun valor(profundidad: Int) {
            if (pos >= s.length) invalido("fin de texto inesperado")
            when (val c = s[pos]) {
                '{' -> objeto(profundidad + 1)
                '[' -> arreglo(profundidad + 1)
                '"' -> cadena()
                't' -> literal("true")
                'f' -> literal("false")
                'n' -> literal("null")
                else -> if (c == '-' || c in '0'..'9') numero() else invalido("carácter inesperado '$c'")
            }
        }

        fun controlarProfundidad(nueva: Int) {
            if (nueva > maxProfundidad) {
                throw ErrorJson(CodigoError.LIMITE_EXCEDIDO, "posición $pos: anidamiento mayor que $maxProfundidad")
            }
        }

        fun objeto(profundidad: Int) {
            controlarProfundidad(profundidad)
            pos++ // {
            saltarEspacios()
            if (pos < s.length && s[pos] == '}') {
                pos++
                sb.append("{}")
                return
            }
            sb.append('{')
            while (true) {
                saltarEspacios()
                if (pos >= s.length) invalido("fin de texto inesperado")
                if (s[pos] != '"') invalido("se esperaba una clave entre comillas")
                sangria(profundidad)
                cadena()
                saltarEspacios()
                if (pos >= s.length || s[pos] != ':') invalido("se esperaba ':'")
                pos++
                sb.append(": ")
                saltarEspacios()
                valor(profundidad)
                saltarEspacios()
                if (pos >= s.length) invalido("fin de texto inesperado")
                when (s[pos]) {
                    ',' -> {
                        pos++
                        sb.append(',')
                    }
                    '}' -> {
                        pos++
                        sangria(profundidad - 1)
                        sb.append('}')
                        return
                    }
                    else -> invalido("se esperaba ',' o '}'")
                }
            }
        }

        fun arreglo(profundidad: Int) {
            controlarProfundidad(profundidad)
            pos++ // [
            saltarEspacios()
            if (pos < s.length && s[pos] == ']') {
                pos++
                sb.append("[]")
                return
            }
            sb.append('[')
            while (true) {
                saltarEspacios()
                sangria(profundidad)
                valor(profundidad)
                saltarEspacios()
                if (pos >= s.length) invalido("fin de texto inesperado")
                when (s[pos]) {
                    ',' -> {
                        pos++
                        sb.append(',')
                    }
                    ']' -> {
                        pos++
                        sangria(profundidad - 1)
                        sb.append(']')
                        return
                    }
                    else -> invalido("se esperaba ',' o ']'")
                }
            }
        }

        fun literal(palabra: String) {
            if (!s.startsWith(palabra, pos)) invalido("valor no válido")
            pos += palabra.length
            sb.append(palabra)
        }

        fun cadena() {
            val inicio = pos
            pos++ // comilla de apertura
            while (true) {
                if (pos >= s.length) invalido("cadena sin cerrar")
                val c = s[pos]
                when {
                    c == '"' -> {
                        pos++
                        sb.append(s, inicio, pos)
                        return
                    }
                    c < ' ' -> invalido("carácter de control sin escapar en cadena")
                    c == '\\' -> {
                        pos++
                        if (pos >= s.length) invalido("cadena sin cerrar")
                        when (s[pos]) {
                            '"', '\\', '/', 'b', 'f', 'n', 'r', 't' -> pos++
                            'u' -> {
                                pos++
                                for (k in 0 until 4) {
                                    if (pos >= s.length || !esHex(s[pos])) invalido("escape \\u no válido")
                                    pos++
                                }
                            }
                            else -> invalido("escape no válido")
                        }
                    }
                    else -> pos++
                }
            }
        }

        fun esHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

        fun digitos(): Int {
            val ini = pos
            while (pos < s.length && s[pos] in '0'..'9') pos++
            return pos - ini
        }

        fun numero() {
            val inicio = pos
            if (s[pos] == '-') pos++
            if (pos >= s.length || s[pos] !in '0'..'9') invalido("número no válido")
            if (s[pos] == '0') pos++ else digitos()
            if (pos < s.length && s[pos] == '.') {
                pos++
                if (digitos() == 0) invalido("número no válido")
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                if (digitos() == 0) invalido("número no válido")
            }
            sb.append(s, inicio, pos)
        }
    }
}