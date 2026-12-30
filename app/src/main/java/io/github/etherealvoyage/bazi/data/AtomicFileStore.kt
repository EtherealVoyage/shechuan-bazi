package io.github.etherealvoyage.bazi.data

import androidx.core.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException

interface AtomicByteStore {
    fun readBytesOrNull(): ByteArray?
    fun writeBytes(bytes: ByteArray)
}

// 借助 AtomicFile 的临时文件写 + 原子替换语义，避免写一半断电或崩溃破坏原设置。
// 延迟解析文件路径，避免主线程创建容器时触发 Context.getFilesDir() 的目录检查。
class AndroidAtomicFileStore(private val fileProvider: () -> File) : AtomicByteStore {
    constructor(file: File) : this({ file })

    private val resolved: Pair<File, AtomicFile> by lazy {
        val target = fileProvider()
        target to AtomicFile(target)
    }

    override fun readBytesOrNull(): ByteArray? = try {
        // 不提前判断 file.exists()：写入中途崩溃时可能只剩 .bak，直接交由 openRead 尝试恢复。
        resolved.second.readFully()
    } catch (_: FileNotFoundException) {
        null
    }

    override fun writeBytes(bytes: ByteArray) {
        val (file, atomicFile) = resolved
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
            throw IOException("无法创建设置目录：${parent.absolutePath}")
        }
        var stream: FileOutputStream? = null
        try {
            stream = atomicFile.startWrite()
            stream.write(bytes)
            stream.flush()
            atomicFile.finishWrite(stream)
        } catch (e: Throwable) {
            if (stream != null) {
                atomicFile.failWrite(stream)
            }
            throw e
        }
    }
}
