package com.example.c001apk.compose.ui.base

import androidx.compose.runtime.mutableStateMapOf

/**
 * 全局收藏状态同步缓存（与 [LikeStateSync] 同构）。
 *
 * 问题：在详情页 / 用户主页 / 消息页 收藏后返回列表，列表项的收藏图标/数量不更新
 * （各页面是独立的 ViewModel，各自持有 loadingState，data.userAction.collect 是旧值）。
 *
 * 方案：收藏接口调用后把新状态写入这里（id -> CollectedState）。
 * FeedCard 渲染时先查此缓存，命中则覆盖 data 里的默认值 → 全局实时同步。
 */
data class CollectedState(
    val collected: Boolean,
    val count: String?,
)

object CollectStateSync {

    /** id -> 收藏后的最新状态（覆盖 data.userAction.collect / data.favnum） */
    val overrides = mutableStateMapOf<String, CollectedState>()

    /** 是否命中缓存 */
    fun get(id: String?): CollectedState? = id?.let { overrides[it] }

    /**
     * 写入收藏状态。
     * @param collected 操作后是否已收藏
     * @param count 收藏数（可为空，表示不改数字）
     */
    fun update(id: String?, collected: Boolean, count: String?) {
        if (id.isNullOrEmpty()) return
        overrides[id] = CollectedState(collected = collected, count = count)
    }

    /** 清空（退出登录等场景） */
    fun clear() = overrides.clear()
}
