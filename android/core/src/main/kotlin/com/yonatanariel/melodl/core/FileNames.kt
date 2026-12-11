package com.yonatanariel.melodl.core

object FileNames {
    private val illegal = Regex("""[\\/:*?"<>|\u0000-\u001f]""")

    /** Safe display name for the phone's Music folder, keeping the extension. */
    fun sanitize(name: String, maxLength: Int = 150): String {
        val ext = name.substringAfterLast('.', "").takeIf { it.length in 1..5 && it != name }
        val base = (if (ext != null) name.dropLast(ext.length + 1) else name)
            .replace(illegal, "_")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.')
            .take(maxLength)
            .ifBlank { "audio" }
        return if (ext != null) "$base.${ext.lowercase()}" else base
    }
}
