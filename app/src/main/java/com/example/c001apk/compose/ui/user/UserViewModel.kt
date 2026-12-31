package com.example.c001apk.compose.ui.user

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.example.c001apk.compose.logic.model.HomeFeedResponse
import com.example.c001apk.compose.logic.repository.BlackListRepo
import com.example.c001apk.compose.logic.repository.NetworkRepo
import com.example.c001apk.compose.logic.state.LoadingState
import com.example.c001apk.compose.ui.base.BaseViewModel
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Created by bggRGjQaUbCoE on 2024/6/4
 */
@HiltViewModel(assistedFactory = UserViewModel.ViewModelFactory::class)
class UserViewModel @AssistedInject constructor(
    @Assisted var uid: String,
    networkRepo: NetworkRepo,
    blackListRepo: BlackListRepo,
) : BaseViewModel(networkRepo, blackListRepo) {

    @AssistedFactory
    interface ViewModelFactory {
        fun create(uid: String): UserViewModel
    }

    var userState by mutableStateOf<LoadingState<HomeFeedResponse.Data>>(LoadingState.Loading)
        private set

    init {
        fetchUserProfile()
    }

    lateinit var username: String
    var isBlocked by mutableStateOf(false)

    private fun fetchUserProfile() {
        viewModelScope.launch(Dispatchers.IO) {
            networkRepo.getUserSpace(uid)
                .collect { state ->
                    if (state is LoadingState.Success) {
                        userState = state
                        val response = state.response
                        uid = response.uid.orEmpty()
                        username = response.username.orEmpty()
                        isBlocked = blackListRepo.checkUid(uid)
                        if (isBlocked)
                            loadingState = LoadingState.Error("$username 已被拉黑")
                        else
                            fetchData()
                    } else if (state is LoadingState.Error && state.errMsg.startsWith("http")) {
                        // 服务端返回 status=-10001 + message=URL：这是「跳转类」响应，
                        // 不是错误。典型例子是酷安小秘书(uid=10086)：
                        // /v6/user/space?uid=10086 -> https://m.coolapk.com/mp/user/xms
                        // 该网页早已下线(400)，所以改走 feedList 兜底拿到用户信息。
                        // 注意：不能先把 Error 赋给 userState，否则 LoadingCard 会先
                        // 把那个 URL 渲染出来闪一下，再被兜底结果覆盖。
                        fallbackFromFeedList()
                    } else {
                        userState = state
                    }
                    isRefreshing = false
                }
        }
    }

    /** getUserSpace 返回跳转类响应时的兜底：用 feedList 首条数据当用户信息。 */
    private suspend fun fallbackFromFeedList() {
        var got: HomeFeedResponse.Data? = null
        networkRepo.getUserFeed(uid, 1, null).collect { state ->
            if (state is LoadingState.Success) {
                // feedList 返回的每条都是 Data，字段 uid/username/userAvatar 齐全，
                // 直接拿首条当用户主页信息用，避免构造空壳 Data
                got = state.response.firstOrNull { !it.username.isNullOrEmpty() }
            }
        }
        val info = got
        if (info != null) {
            userState = LoadingState.Success(info)
            uid = info.uid.orEmpty()
            username = info.username.orEmpty()
            isBlocked = blackListRepo.checkUid(uid)
            if (isBlocked) loadingState = LoadingState.Error("$username 已被拉黑")
            else fetchData()
        } else {
            // 拿不到用户信息：给出可读提示，而不是把 URL 甩给用户
            userState = LoadingState.Error("该用户暂无公开主页")
        }
    }

    override suspend fun customFetchData() = networkRepo.getUserFeed(uid, page, lastItem)

    private fun handleBlocked() {
        viewModelScope.launch {
            isRefreshing = true
            delay(50)
            isRefreshing = false
        }
        loadingState = LoadingState.Error("$username 已被拉黑")
    }

    var isPull = false
    override fun refresh() {
        if (!isRefreshing && !isLoadMore) {
            if (userState is LoadingState.Success) {
                if (isBlocked) {
                    handleBlocked()
                } else {
                    page = 1
                    isEnd = false
                    isLoadMore = false
                    isRefreshing = true
                    firstItem = null
                    lastItem = null
                    fetchData()
                }
            } else {
                if (isPull) {
                    isPull = false
                    viewModelScope.launch {
                        isRefreshing = true
                        delay(50)
                        isRefreshing = false
                    }
                }
                userState = LoadingState.Loading
                fetchUserProfile()
            }
        }
    }

    override fun loadMore() {
        if (isBlocked) {
            handleBlocked()
        } else {
            super.loadMore()
        }
    }

    override fun handleFollowResponse(follow: Int): Boolean {
        val response = (userState as LoadingState.Success).response.copy(isFollow = follow)
        userState = LoadingState.Success(response)
        return true
    }

    override fun handleResponse(response: List<HomeFeedResponse.Data>): List<HomeFeedResponse.Data>? {
        isEnd = response.lastOrNull()?.entityTemplate == "noMoreDataCard"
        return null
    }

    override fun onBlockUser(uid: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (isBlocked)
                blackListRepo.deleteUid(uid)
            else
                blackListRepo.saveUid(uid)
            isBlocked = !isBlocked
        }
    }

}