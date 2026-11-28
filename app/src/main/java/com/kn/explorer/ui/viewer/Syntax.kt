package com.kn.explorer.ui.viewer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Light syntax colouring for common text and code files. Skipped for big files to stay fast. */
class SyntaxTransformation(private val ext: String) : VisualTransformation {
    private var lastIn = ""
    private var lastOut: AnnotatedString = AnnotatedString("")

    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        if (s != lastIn) { lastOut = highlight(s); lastIn = s }
        return TransformedText(lastOut, OffsetMapping.Identity)
    }

    private val kw = Color(0xFFC792EA); private val str = Color(0xFF9CD67C); private val com = Color(0xFF6F8A8C)
    private val num = Color(0xFF6CB6FF); private val tag = Color(0xFF40E0D0); private val key = Color(0xFFE8C26A)

    private val keywords: Set<String> = when (ext) {
        "kt", "java", "ts", "tsx", "js", "jsx", "c", "h", "cpp", "go", "rs", "swift", "php", "gradle" ->
            ("abstract as break case catch class const continue data default do else enum export extends false final finally for fun function " +
                "if implements import in interface let new null object override package private protected public return static super switch this throw " +
                "true try typealias val var void when while with yield async await def struct impl pub mut fn use mod").split(' ').toSet()
        "py" -> "and as assert break class continue def del elif else except False finally for from global if import in is lambda None nonlocal not or pass raise return True try while with yield async await".split(' ').toSet()
        "sh", "bat", "cmd" -> "if then else elif fi for while do done case esac function in echo exit return set export local".split(' ').toSet()
        "sql" -> "select from where insert into update delete create table drop alter join left right inner outer on group by order having limit values set and or not null as distinct union".split(' ').toSet()
        "json" -> setOf("true", "false", "null")
        else -> emptySet()
    }

    private fun highlight(s: String): AnnotatedString {
        if (s.length > 250_000) return AnnotatedString(s)
        val kind = when (ext) {
            "xml", "html", "htm", "svg" -> "markup"
            "md", "txt", "log", "csv", "tsv", "srt", "vtt" -> "plain"
            else -> "code"
        }
        if (kind == "plain") return AnnotatedString(s)
        return buildAnnotatedString {
            append(s)
            fun paint(re: Regex, c: Color, group: Int = 0) {
                for (m in re.findAll(s)) {
                    val r = if (group == 0) m.range else (m.groups[group]?.range ?: continue)
                    addStyle(SpanStyle(color = c), r.first, r.last + 1)
                }
            }
            if (kind == "markup") {
                paint(Regex("</?[A-Za-z][\\w:.-]*"), tag)
                paint(Regex("\\b[\\w:-]+(?==)"), key)
                paint(Regex("\"[^\"\\n]*\""), str)
                paint(Regex("<!--[\\s\\S]*?-->"), com)
                return@buildAnnotatedString
            }
            paint(Regex("\\b\\d+(\\.\\d+)?\\b"), num)
            if (keywords.isNotEmpty()) {
                val ci = ext == "sql"
                paint(Regex("\\b(" + keywords.joinToString("|") + ")\\b", if (ci) setOf(RegexOption.IGNORE_CASE) else emptySet()), kw)
            }
            if (ext == "json") paint(Regex("\"(\\\\.|[^\"\\\\\\n])*\"(?=\\s*:)"), key)
            paint(Regex("\"(\\\\.|[^\"\\\\\\n])*\"|'(\\\\.|[^'\\\\\\n])*'"), str)
            when (ext) {
                "py", "sh", "yml", "yaml", "toml", "ini", "conf", "properties", "env" -> paint(Regex("(?m)(^|\\s)#.*$"), com)
                "json" -> {}
                "sql" -> paint(Regex("--.*"), com)
                else -> paint(Regex("//.*"), com)
            }
            if (ext !in setOf("py", "sh", "yml", "yaml", "toml", "ini", "conf", "properties", "env", "json", "sql", "bat", "cmd"))
                paint(Regex("/\\*[\\s\\S]*?\\*/"), com)
        }
    }
}
