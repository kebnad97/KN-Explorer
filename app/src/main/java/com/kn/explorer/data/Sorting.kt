package com.kn.explorer.data

enum class SortBy { NAME, SIZE, DATE, TYPE }

enum class ViewMode { LIST, GRID }

data class SortOrder(val by: SortBy = SortBy.NAME, val ascending: Boolean = true) {
    fun encode(): String = "${by.name}:${if (ascending) 1 else 0}"

    companion object {
        fun decode(s: String?): SortOrder? {
            val parts = s?.split(':') ?: return null
            if (parts.size != 2) return null
            return runCatching { SortOrder(SortBy.valueOf(parts[0]), parts[1] == "1") }.getOrNull()
        }

        /** Size and date feel natural newest/biggest first. */
        fun defaultFor(by: SortBy) = SortOrder(by, ascending = by == SortBy.NAME || by == SortBy.TYPE)
    }
}

data class BrowserPrefs(
    val defaultSort: SortOrder = SortOrder(),
    val folderSorts: Map<String, SortOrder> = emptyMap(),
    val foldersFirst: Boolean = true,
    val viewMode: ViewMode = ViewMode.LIST,
    val showHidden: Boolean = false,
) {
    fun sortFor(path: String): SortOrder = folderSorts[path] ?: defaultSort
}

/** "file2" before "file10", case-insensitive. */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val si = i
                while (i < a.length && a[i].isDigit()) i++
                val sj = j
                while (j < b.length && b[j].isDigit()) j++
                val na = a.substring(si, i).trimStart('0')
                val nb = b.substring(sj, j).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}

fun List<FileItem>.sortedFor(order: SortOrder, foldersFirst: Boolean): List<FileItem> {
    val byName = Comparator<FileItem> { x, y -> NaturalOrder.compare(x.name, y.name) }
    val base: Comparator<FileItem> = when (order.by) {
        SortBy.NAME -> byName
        SortBy.SIZE -> compareBy<FileItem> { if (it.isDirectory) it.childCount.toLong() else it.size }.then(byName)
        SortBy.DATE -> compareBy<FileItem> { it.lastModified }.then(byName)
        SortBy.TYPE -> compareBy<FileItem> { it.extension }.then(byName)
    }
    val directed = if (order.ascending) base else base.reversed()
    val final = if (foldersFirst) compareByDescending<FileItem> { it.isDirectory }.then(directed) else directed
    return sortedWith(final)
}
