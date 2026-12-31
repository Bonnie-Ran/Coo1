package com.example.c001apk.compose.ui.notification

import androidx.lifecycle.viewModelScope
import com.example.c001apk.compose.constant.Constants.EMPTY_STRING
import com.example.c001apk.compose.logic.model.HomeFeedResponse
import com.example.c001apk.compose.logic.repository.BlackListRepo
import com.example.c001apk.compose.logic.repository.NetworkRepo
import com.example.c001apk.compose.logic.state.LoadingState
import com.example.c001apk.compose.ui.base.BaseViewModel
import com.example.c001apk.compose.ui.ffflist.FFFContentViewModel.ActionType
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Created by bggRGjQaUbCoE on 2024/6/13
 */
@HiltViewModel(assistedFactory = NoticeViewModel.ViewModelFactory::class)
class NoticeViewModel @AssistedInject constructor(
    @Assisted val url: String,
    networkRepo: NetworkRepo,
    blackListRepo: BlackListRepo,
) : BaseViewModel(networkRepo, blackListRepo) {

    @AssistedFactory
    interface ViewModelFactory {
        fun create(url: String): NoticeViewModel
    }

    init {
        fetchData()
    }

    override suspend fun customFetchData() = networkRepo.getMessage(url, page, lastItem)

    /** 仅保留酷安小秘书(type=notify_xms)的通知；其余类型在 SYSTEM 页过滤掉 */
    override fun handleResponse(response: List<HomeFeedResponse.Data>): List<HomeFeedResponse.Data>? {
        if (url != URL_SYSTEM) return null
        val filtered = response.filter { it.type == TYPE_XMS }
        // 本页无小秘书通知：如果服务端已经返回不满一页(通常 8 条)，
        // 说明已经到底，置 isEnd 阻止 BaseViewModel 继续递归翻页
        if (filtered.isEmpty() && response.size < PAGE_SIZE) isEnd = true
        return filtered
    }

    override fun handleLoadMore(response: List<HomeFeedResponse.Data>): List<HomeFeedResponse.Data>? {
        if (url != URL_SYSTEM) return null
        return response.filter { it.type == TYPE_XMS }
    }

    /**
     * SYSTEM 页（酷安小秘书）需要在客户端过滤 type=notify_xms。
     * BaseViewModel 在 response 为空时会递归 loadMore() 无限翻页，
     * 这里加保护：已到底就不再翻。
     */
    override fun loadMore() {
        if (url == URL_SYSTEM && isEnd) return
        super.loadMore()
    }

    companion object {
        const val URL_SYSTEM = "/v6/notification/list"
        const val TYPE_XMS = "notify_xms"
        private const val PAGE_SIZE = 8
    }

    var isTop = 0
    lateinit var ukey: String

    fun onHandleMessage(actionType: ActionType) {
        val url = when (actionType) {
            ActionType.TOP -> "/v6/message/${if (isTop == 1) "removeTop" else "addTop"}"
            ActionType.DELETE -> "/v6/message/deleteChat"
            ActionType.DELETE_ALL -> EMPTY_STRING
        }
        viewModelScope.launch(Dispatchers.IO) {
            networkRepo.deleteMessage(url, ukey, null)
                .collect { result ->
                    val data = result.getOrNull()
                    if (data != null) {
                        if (!data.message.isNullOrEmpty()) {
                            toastText = data.message
                        } else if (data.data?.count?.contains("成功") == true) {
                            var response = (loadingState as LoadingState.Success).response
                            response = when (actionType) {
                                ActionType.TOP -> {
                                    if (isTop == 0) {
                                        val actionItem = response.find { it.ukey == ukey }
                                        response.toMutableList().also {
                                            it.remove(actionItem)
                                            actionItem?.let { item ->
                                                item.isTop = 1
                                                it.add(0, item)
                                            }
                                        }
                                    } else {
                                        response.map {
                                            if (it.ukey == ukey) it.copy(isTop = 0)
                                            else it
                                        }
                                    }
                                }

                                ActionType.DELETE -> response.filterNot { it.ukey == ukey }
                                ActionType.DELETE_ALL -> response
                            }
                            loadingState = LoadingState.Success(response)
                            toastText = data.data.count
                        }
                    } else {
                        toastText = result.exceptionOrNull()?.message ?: "请求失败，请稍后重试"
                        result.exceptionOrNull()?.printStackTrace()
                    }
                }
        }
    }

    fun resetUnRead(ukey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            var response = (loadingState as LoadingState.Success).response
            response = response.map { item ->
                if (item.ukey == ukey)
                    item.copy(unreadNum = 0)
                else
                    item
            }
            loadingState = LoadingState.Success(response)
        }
    }

}