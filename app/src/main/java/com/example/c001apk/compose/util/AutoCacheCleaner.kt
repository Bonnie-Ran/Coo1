package com.example.c001apk.compose.util

import android.content.Context
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 自动清理缓存。
 *
 * 策略（简单、可预期、不耗电）：
 * - 开关默认开启，可在设置页关闭；
 * - 阈值默认 200MB，可选 100MB / 200MB / 500MB / 1GB；
 * - 每天最多自动清理一次（last_clean_time 限流），避免每次回到前台都扫盘；
 * - 只在 cacheDir 实际大小超过阈值时才真正清理，否则什么都不做。
 */
object AutoCacheCleaner {

    private const val PREFS = "auto_cache_clean"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_THRESHOLD_MB = "threshold_mb"
    private const val KEY_LAST_CLEAN = "last_clean_time"

    /** 可选阈值（MB） */
    val thresholdOptions = listOf(100, 200, 500, 1024)

    private val running = AtomicBoolean(false)

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = sp(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, value: Boolean) {
        sp(context).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun getThresholdMb(context: Context): Int {
        val v = sp(context).getInt(KEY_THRESHOLD_MB, 200)
        return if (v in thresholdOptions) v else 200
    }

    fun setThresholdMb(context: Context, value: Int) {
        sp(context).edit().putInt(KEY_THRESHOLD_MB, value).apply()
    }

    fun getLastCleanTime(context: Context): Long = sp(context).getLong(KEY_LAST_CLEAN, 0L)

    private fun markCleaned(context: Context) {
        sp(context).edit().putLong(KEY_LAST_CLEAN, System.currentTimeMillis()).apply()
    }

    /** 当前缓存目录的字节数（cacheDir + externalCacheDir） */
    fun currentCacheBytes(context: Context): Long {
        var size = CacheDataManager.getFolderSize(context.cacheDir)
        runCatching {
            context.externalCacheDir?.let { size += CacheDataManager.getFolderSize(it) }
        }
        return size
    }

    /**
     * 检查并按需清理。**必须在 IO 线程调用**（会扫目录大小）。
     *
     * @return true 表示本次确实执行了清理
     */
    fun maybeAutoClean(context: Context): Boolean {
        val ctx = context.applicationContext
        if (!isEnabled(ctx)) return false
        // 防止并发重复清理（onResume + 后台线程可能同时触发）
        if (!running.compareAndSet(false, true)) return false
        try {
            // 每天最多一次
            val last = getLastCleanTime(ctx)
            val dayMs = 24L * 60 * 60 * 1000
            if (last > 0 && System.currentTimeMillis() - last < dayMs) return false

            val threshold = getThresholdMb(ctx).toLong() * 1024 * 1024
            val size = currentCacheBytes(ctx)
            if (size < threshold) return false

            CacheDataManager.clearAllCache(ctx)
            // Mojito 大图缓存目录也清掉内容（保留目录）
            runCatching {
                File(ctx.cacheDir, "mojito_images").listFiles()?.forEach { it.deleteRecursively() }
            }
            markCleaned(ctx)
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        } finally {
            running.set(false)
        }
    }

    /** 供 UI 显示：上次自动清理时间，0 表示从未 */
    fun lastCleanTimeText(context: Context): String {
        val t = getLastCleanTime(context)
        if (t <= 0L) return "尚未自动清理"
        val fmt = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
        return fmt.format(java.util.Date(t))
    }
}
