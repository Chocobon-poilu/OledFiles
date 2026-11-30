package com.oled.files
import android.content.Context
import java.io.File

class Repo(ctx: Context) {
    val trash = File(ctx.filesDir, "trash").apply { mkdirs() }
    fun list(d: File) = (d.listFiles() ?: emptyArray()).filter { !it.name.startsWith(".") }
        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    fun search(root: File, q: String) = root.walkTopDown().filter { it.name.contains(q, true) }.take(300).toList()
    fun copy(f: File, dir: File) = f.copyRecursively(File(dir, f.name), true)
    fun move(f: File, dir: File) = f.renameTo(File(dir, f.name)) || (copy(f, dir) && f.deleteRecursively())
    fun rename(f: File, n: String) = f.renameTo(File(f.parentFile, n))
    fun mkdir(d: File, n: String) = File(d, n).mkdirs()
    fun toTrash(f: File) {
        val id = System.currentTimeMillis().toString()
        File(trash, "$id.path").writeText(f.absolutePath)
        val box = File(trash, id).apply { mkdirs() }
        move(f, box)
    }
    fun items() = (trash.listFiles { x -> x.isDirectory } ?: emptyArray()).sortedByDescending { it.name }
        .mapNotNull { box -> box.listFiles()?.firstOrNull()?.let { Triple(box, it, File(trash, "${box.name}.path").readText()) } }
    fun restore(box: File, f: File, origin: String) {
        val o = File(origin); o.parentFile?.mkdirs()
        val dest = if (o.exists()) File(o.parentFile, "restauré_${o.name}") else o
        f.renameTo(dest) || (f.copyRecursively(dest) && f.deleteRecursively()); purge(box)
    }
    fun purge(box: File) { box.deleteRecursively(); File(trash, "${box.name}.path").delete() }
    fun emptyTrash() = items().forEach { purge(it.first) }
    fun size(f: File) = if (f.isDirectory) "" else f.length().let { when { it > 1 shl 30 -> "%.1f Go".format(it / 1e9); it > 1 shl 20 -> "%.1f Mo".format(it / 1e6); else -> "${it / 1024} Ko" } }
}
