package com.example.c001apk.compose.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.isVisible
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.c001apk.compose.ui.base.BaseViewModel
import com.example.c001apk.compose.ui.collection.CollectionPickDialog
import com.example.c001apk.compose.ui.collection.CollectionPickViewModel
import com.example.c001apk.compose.util.ReportType
import com.example.c001apk.compose.util.isScrollingUp
import com.example.c001apk.compose.util.makeToast

/**
 * Created by bggRGjQaUbCoE on 2024/6/10
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommonScreen(
    viewModel: BaseViewModel,
    refreshState: Boolean?,
    resetRefreshState: () -> Unit,
    paddingValues: PaddingValues = PaddingValues(),
    needTopPadding: Boolean = false,
    onViewUser: (String) -> Unit,
    onViewFeed: (String, Boolean) -> Unit,
    onOpenLink: (String, String?) -> Unit,
    onCopyText: (String?) -> Unit,
    isHomeFeed: Boolean = false,
    onReport: ((String, ReportType) -> Unit)? = null,
    onViewFFFList: ((String?, String, String?, String?) -> Unit)? = null,
    onHandleRecent: ((String, String, String, Int) -> Unit)? = null,
    onHandleMessage: ((String, Int) -> Unit)? = null,
    onViewChat: ((String, String, String) -> Unit)? = null,
    onDeleteNotice: ((String) -> Unit)? = null,
    onCollect: ((String, Boolean) -> Unit)? = null,
    onCollectPick: ((String) -> Unit)? = null,
    onDeleteCollection: ((String) -> Unit)? = null,
    isScrollingUp: ((Boolean) -> Unit)? = null,
    /** 列表里所有条目都视为已收藏（收藏单内容页） */
    forceCollected: Boolean = false,
    /** 正在播放抽走动画的条目 id */
    collapsingIds: Set<String> = emptySet(),
) {

    val view = LocalView.current
    val layoutDirection = LocalLayoutDirection.current
    val state = rememberPullToRefreshState()
    val lazyListState = rememberLazyListState()

    // 默认收藏处理：所有用 CommonScreen 的页面（通知/话题/搜索/应用/轮播等）
    // 都能点收藏，不需要每个页面自己接 CollectionPickViewModel。
    val context = LocalContext.current
    val defaultPickViewModel = hiltViewModel<CollectionPickViewModel>()
    var collectTarget by remember { mutableStateOf<String?>(null) }
    val effectiveOnCollect = onCollect ?: { feedId, want ->
        defaultPickViewModel.quickFavorite(feedId, want) { needPick, _, msg ->
            if (needPick) collectTarget = feedId
            if (msg.isNotEmpty()) context.makeToast(msg)
        }
    }
    val effectiveOnCollectPick = onCollectPick ?: { feedId ->
        collectTarget = feedId
    }

    LaunchedEffect(refreshState) {
        if (refreshState == true) {
            resetRefreshState()
            if (view.isVisible) {
                viewModel.refresh()
                lazyListState.scrollToItem(0)
            }
        }
    }

    isScrollingUp?.let {
        it(lazyListState.isScrollingUp())
    }

    PullToRefreshBox(
        modifier = Modifier.padding(
            start = paddingValues.calculateLeftPadding(layoutDirection),
            end = paddingValues.calculateRightPadding(layoutDirection),
            top = if (needTopPadding) paddingValues.calculateTopPadding() else 0.dp
        ),
        state = state,
        isRefreshing = viewModel.isRefreshing,
        onRefresh = viewModel::refresh,
        indicator = {
            PullToRefreshDefaults.Indicator(
                modifier = Modifier.align(Alignment.TopCenter),
                isRefreshing = viewModel.isRefreshing,
                state = state,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(
                top = 10.dp,
                bottom = 120.dp + paddingValues.calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            state = lazyListState
        ) {

            ItemCard(
                loadingState = viewModel.loadingState,
                loadMore = viewModel::loadMore,
                isEnd = viewModel.isEnd,
                onViewUser = onViewUser,
                onViewFeed = onViewFeed,
                onOpenLink = onOpenLink,
                onCopyText = onCopyText,
                isHomeFeed = isHomeFeed,
                onReport = onReport,
                onViewFFFList = onViewFFFList,
                onLike = viewModel::onLike,
                onDelete = { id, deleteType, _ ->
                    viewModel.onDelete(id, deleteType)
                },
                onBlockUser = { uid, _ ->
                    viewModel.onBlockUser(uid)
                },
                onFollowUser = viewModel::onFollowUser,
                onHandleRecent = onHandleRecent,
                onHandleMessage = onHandleMessage,
                onViewChat = onViewChat,
                onDeleteNotice = onDeleteNotice,
                onCollect = effectiveOnCollect,
                onCollectPick = effectiveOnCollectPick,
                onDeleteCollection = onDeleteCollection,
                forceCollected = forceCollected,
                collapsingIds = collapsingIds,
            )

            FooterCard(
                modifier = Modifier.padding(horizontal = 10.dp),
                footerState = viewModel.footerState,
                loadMore = viewModel::loadMore,
                isFeed = false
            )

        }
    }

    collectTarget?.let { feedId ->
        CollectionPickDialog(
            targetId = feedId,
            onDismiss = { collectTarget = null },
            onCollected = { collectTarget = null },
        )
    }

}