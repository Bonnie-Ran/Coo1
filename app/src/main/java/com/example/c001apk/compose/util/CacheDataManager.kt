package com.example.c001apk.compose.util

import android.content.Context
import android.os.Environment
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import java.io.File
import java.text.DecimalFormat

object CacheDataManager {
    /**
     * 获取整体缓存大小
     *
     * @param context
     * @return
     * @throws Exception
     */
    @Throws(Exception::class)
    fun getTotalCacheSize(context: Context): String {
        var cacheSize = getFolderSize(context.cacheDir)
        if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
            cacheSize += getFolderSize(context.externalCacheDir)
        }
        return getFormatSize(cacheSize)
    }

    /**
     * 获取文件
     * Context.getExternalFilesDir() --> SDCard/Android/data/你的应用的包名/files/ 目录，一般放一些长时间保存的数据
     * Context.getExternalCacheDir() --> SDCard/Android/data/你的应用包名/cache/目录，一般存放临时缓存数据
     *
     * @param file
     * @return
     * @throws Exception
     */
    @Throws(Exception::class)
    fun getFolderSize(file: File?): Long {
        var size: Long = 0
        try {
            file?.listFiles()?.forEach { value ->
                // 如果下面还有文件
                size = if (value.isDirectory()) {
                    size + getFolderSize(value)
                } else {
                    size + value.length()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return size
    }

    /**
     * 格式化单位
     *
     * @param size
     */
    private fun getFormatSize(size: Long): String {
        val k = 1.shl(10)
        val m = 1.shl(20)
        val g = 1.shl(30)
        val df = DecimalFormat("0.00")
        return if (size >= g) {
            df.format(size.toFloat() / g) + "GB"
        } else if (size >= m) {
            df.format(size.toFloat() / m) + "MB"
        } else if (size >= k) {
            df.format(size.toFloat() / k) + "KB"
        } else {
            "$size B"
        }
    }

    /**
     * 清空方法
     *
     * 只删除 cacheDir 内部的子项，**保留 cacheDir 目录本身**。
     * 旧实现把 cacheDir 自己 delete() 掉了，系统不会自动重建，
     * 导致清理一次之后 Coil / Mojito / OkHttp 全部写不进缓存，只能手动「清除数据」恢复。
     *
     * @param context
     */
    @OptIn(ExperimentalCoilApi::class)
    fun clearAllCache(context: Context) {
        // 先走 Coil 自己的 API 清内存 + 磁盘缓存（它会正确维护 DiskLruCache 的 journal）
        runCatching { Coil.imageLoader(context).memoryCache?.clear() }
        runCatching { Coil.imageLoader(context).diskCache?.clear() }
        // 再清 cacheDir / externalCacheDir 里的残留（保留目录本身）
        clearDirContents(context.cacheDir)
        if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
            clearDirContents(context.externalCacheDir)
        }
        // 双保险：cacheDir 必须存在，后续所有写缓存都依赖它
        runCatching {
            if (!context.cacheDir.exists()) context.cacheDir.mkdirs()
        }
    }

    /**
     * 清空目录内容：
     * - 一级文件（如 topic_blacklist.lck / user_blacklist.lck）直接删；
     * - 一级子目录（image_cache = Coil diskCache，mojito_images = 大图缓存）保留目录本身，
     *   只递归清空里面的文件。Coil 的 DiskLruCache 持有目录引用，目录被删掉后写入会持续失败。
     */
    private fun clearDirContents(dir: File?) {
        if (dir == null || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            runCatching {
                if (child.isDirectory) {
                    child.listFiles()?.forEach { grandChild -> deleteRecursively(grandChild) }
                } else {
                    child.delete()
                }
            }
        }
    }

    /**
     * 递归删除文件或目录，返回是否删除成功；不使用 fail-fast，尽量删干净。
     */
    private fun deleteRecursively(file: File): Boolean {
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                deleteRecursively(child)
            }
        }
        return runCatching { file.delete() }.getOrDefault(false)
    }
}
