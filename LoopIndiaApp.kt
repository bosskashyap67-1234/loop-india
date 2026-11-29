package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AdMobPolicyController
import com.example.data.LoopUserRepository
import com.example.data.LoopVideoRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.model.UiState
import com.example.ui.theme.LoopNavy
import com.example.ui.theme.LoopNavyDeep
import com.example.ui.theme.LoopNavySurface
import com.example.ui.theme.LoopOrange
import com.example.ui.theme.LoopWhite
import com.example.viewmodel.LoopFeedViewModel
import com.example.viewmodel.LoopSessionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

enum class LoopDestination(
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  HOME(R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
  EXPLORE(R.string.nav_explore, Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_explore"),
  UPLOAD(R.string.nav_upload, Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline, "nav_upload"),
  REWARDS(R.string.nav_rewards, Icons.Rounded.CardGiftcard, Icons.Outlined.CardGiftcard, "nav_rewards"),
  PROFILE(R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile"),
}

@Composable
fun LoopIndiaApp() {
  val authState by remember { Firebase.auth.authStateFlow() }
    .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

  val user = authState
  if (user == null) {
    AuthAndOnboardingScreen(onAuthSuccess = {})
  } else {
    key(user.uid) {
      AuthenticatedLoopShell(uid = user.uid)
    }
  }
}

@Composable
private fun AuthenticatedLoopShell(uid: String) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val sessionViewModel: LoopSessionViewModel = viewModel(
    key = "session_$uid",
    factory = viewModelFactory {
      initializer {
        val app = this[APPLICATION_KEY]!!
        LoopSessionViewModel(
          userRepo = LoopUserRepository(app),
          currentUserId = uid,
        )
      }
    },
  )

  val feedViewModel: LoopFeedViewModel = viewModel(
    key = "feed_$uid",
    factory = viewModelFactory {
      initializer {
        val app = this[APPLICATION_KEY]!!
        LoopFeedViewModel(
          videoRepo = LoopVideoRepository(app),
          currentUserId = uid,
        )
      }
    },
  )

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(sessionViewModel, feedViewModel) {
    sessionViewModel.bannerMessage.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }
  LaunchedEffect(feedViewModel) {
    feedViewModel.feedEvent.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  val userProfileState by sessionViewModel.userProfile.collectAsStateWithLifecycle()
  val privateInfoState by sessionViewModel.privateInfo.collectAsStateWithLifecycle()
  val walletState by sessionViewModel.walletSummary.collectAsStateWithLifecycle()
  val walletTransactionsState by sessionViewModel.walletTransactions.collectAsStateWithLifecycle()
  val rechargeRequestsState by sessionViewModel.rechargeRequests.collectAsStateWithLifecycle()
  val monetizationAppsState by sessionViewModel.monetizationApps.collectAsStateWithLifecycle()
  val subscriptionsState by sessionViewModel.subscriptions.collectAsStateWithLifecycle()
  val paymentsState by sessionViewModel.payments.collectAsStateWithLifecycle()
  val notificationsState by sessionViewModel.notifications.collectAsStateWithLifecycle()
  val blockedUsersState by sessionViewModel.blockedUsers.collectAsStateWithLifecycle()
  val isSessionBusy by sessionViewModel.isBusy.collectAsStateWithLifecycle()

  val publicVideosState by feedViewModel.publicVideos.collectAsStateWithLifecycle()
  val myVideosState by feedViewModel.myVideos.collectAsStateWithLifecycle()
  val publicCreatorsState by feedViewModel.publicCreators.collectAsStateWithLifecycle()
  val bookmarksState by feedViewModel.bookmarks.collectAsStateWithLifecycle()
  val watchHistoryState by feedViewModel.watchHistory.collectAsStateWithLifecycle()
  val followingState by feedViewModel.following.collectAsStateWithLifecycle()
  val draftsState by feedViewModel.drafts.collectAsStateWithLifecycle()
  val activeCommentsState by feedViewModel.activeComments.collectAsStateWithLifecycle()
  val likedVideoIds by feedViewModel.likedVideoIds.collectAsStateWithLifecycle()
  val activeCommentVideoId by feedViewModel.activeCommentVideoId.collectAsStateWithLifecycle()
  val selectedQuality by feedViewModel.selectedQuality.collectAsStateWithLifecycle()
  val isMuted by feedViewModel.isMuted.collectAsStateWithLifecycle()
  val isUploading by feedViewModel.isUploading.collectAsStateWithLifecycle()

  val userProfile = (userProfileState as? UiState.Success)?.data
  val privateInfo = (privateInfoState as? UiState.Success)?.data
  val followingIds = remember(followingState) {
    (followingState as? UiState.Success)?.data?.map { it.creatorId }?.toSet().orEmpty()
  }
  val bookmarkedIds = remember(bookmarksState) {
    (bookmarksState as? UiState.Success)?.data?.map { it.videoId }?.toSet().orEmpty()
  }
  val blockedUserIds = remember(blockedUsersState) {
    (blockedUsersState as? UiState.Success)?.data?.map { it.blockedUserId }?.toSet().orEmpty()
  }
  val watchHistoryList = remember(watchHistoryState) {
    (watchHistoryState as? UiState.Success)?.data.orEmpty()
  }
  val realCreatorIds = remember(publicCreatorsState) {
    (publicCreatorsState as? UiState.Success)?.data?.map { it.userId }?.toSet().orEmpty()
  }

  var currentDestination by remember { mutableStateOf(LoopDestination.HOME) }
  var rewardsShowPremium by remember { mutableStateOf(false) }

  BackHandler(enabled = currentDestination != LoopDestination.HOME) {
    currentDestination = LoopDestination.HOME
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(LoopNavy),
  ) {
    val useNavRail = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useNavRail) {
        NavigationRail(
          containerColor = LoopNavyDeep,
          contentColor = LoopWhite,
          modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding(),
        ) {
          Spacer(Modifier.weight(0.2f))
          LoopDestination.entries.forEach { dest ->
            val selected = currentDestination == dest
            NavigationRailItem(
              selected = selected,
              onClick = {
                if (dest != LoopDestination.REWARDS) rewardsShowPremium = false
                currentDestination = dest
              },
              icon = {
                Icon(
                  imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                  contentDescription = stringResource(dest.labelRes),
                )
              },
              label = { Text(stringResource(dest.labelRes)) },
              colors = NavigationRailItemDefaults.colors(
                selectedIconColor = LoopOrange,
                selectedTextColor = LoopOrange,
                indicatorColor = LoopNavySurface,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ),
              modifier = Modifier.testTag(dest.testTag),
            )
          }
          Spacer(Modifier.weight(1f))
        }
      }

      Scaffold(
        containerColor = LoopNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
          if (!useNavRail) {
            NavigationBar(
              containerColor = LoopNavyDeep,
              contentColor = LoopWhite,
            ) {
              LoopDestination.entries.forEach { dest ->
                val selected = currentDestination == dest
                NavigationBarItem(
                  selected = selected,
                  onClick = {
                    if (dest != LoopDestination.REWARDS) rewardsShowPremium = false
                    currentDestination = dest
                  },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = stringResource(dest.labelRes),
                    )
                  },
                  label = {
                    Text(
                      text = stringResource(dest.labelRes),
                      maxLines = 1,
                    )
                  },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = LoopOrange,
                    selectedTextColor = LoopOrange,
                    indicatorColor = LoopNavySurface,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          }
        },
        modifier = Modifier.weight(1f),
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
          when (currentDestination) {
            LoopDestination.HOME -> {
              HomeFeedScreen(
                currentUserId = uid,
                userProfile = userProfile,
                videosState = publicVideosState,
                followingIds = followingIds,
                bookmarkedIds = bookmarkedIds,
                likedVideoIds = likedVideoIds,
                blockedUserIds = blockedUserIds,
                watchHistory = watchHistoryList,
                realCreatorIds = realCreatorIds,
                selectedQuality = selectedQuality,
                isMuted = isMuted,
                commentsState = activeCommentsState,
                activeCommentVideoId = activeCommentVideoId,
                onSelectQuality = feedViewModel::setQuality,
                onToggleMute = feedViewModel::toggleMute,
                onCheckLikeStatus = feedViewModel::checkLikeStatus,
                onToggleLike = { video ->
                  feedViewModel.toggleLike(video) {
                    sessionViewModel.claimEngagementReward(
                      type = "like_reward",
                      points = 2L,
                      title = "Liked @${video.creatorUsername}'s reel",
                    )
                  }
                },
                onToggleBookmark = feedViewModel::toggleBookmark,
                onToggleFollow = { video, currentlyFollowing, isReal ->
                  feedViewModel.toggleFollow(
                    creatorId = video.creatorId,
                    creatorUsername = video.creatorUsername,
                    currentlyFollowing = currentlyFollowing,
                    isRealFirestoreUser = isReal,
                  )
                },
                onOpenComments = feedViewModel::openComments,
                onPostComment = { video, text, parentId ->
                  val uname = userProfile?.username?.takeIf { it.isNotBlank() } ?: "loop_user"
                  feedViewModel.addComment(video, uname, text, parentId)
                },
                onRecordWatch = { video, watchSec ->
                  feedViewModel.recordWatch(video, watchSec) {
                    sessionViewModel.claimEngagementReward(
                      type = "watch_reward",
                      points = 5L,
                      title = "Watched @${video.creatorUsername}'s reel",
                    )
                  }
                },
                onShareVideo = feedViewModel::recordShare,
                onReportVideo = { video, reason ->
                  feedViewModel.submitReport("video", video.id, reason)
                },
                onBlockCreator = { video ->
                  sessionViewModel.blockUser(video.creatorId, video.creatorUsername)
                },
                onNavigateToUpload = { currentDestination = LoopDestination.UPLOAD },
                onNavigateToPremium = {
                  rewardsShowPremium = true
                  currentDestination = LoopDestination.REWARDS
                },
              )
            }

            LoopDestination.EXPLORE -> {
              ExploreScreen(
                currentUserId = uid,
                videosState = publicVideosState,
                creatorsState = publicCreatorsState,
                followingIds = followingIds,
                blockedUserIds = blockedUserIds,
                onToggleFollowCreator = { creator, currentlyFollowing ->
                  feedViewModel.toggleFollow(
                    creatorId = creator.userId,
                    creatorUsername = creator.username,
                    currentlyFollowing = currentlyFollowing,
                    isRealFirestoreUser = true,
                  )
                },
              )
            }

            LoopDestination.UPLOAD -> {
              UploadScreen(
                userProfile = userProfile,
                draftsState = draftsState,
                myVideosState = myVideosState,
                isUploading = isUploading,
                onPublishVideo = { caption, hashtags, category, soundName, videoUri, thumbPath, durationSec, qualityLabel, onSuccess ->
                  val profile = userProfile ?: return@UploadScreen
                  feedViewModel.publishVideo(
                    profile = profile,
                    caption = caption,
                    hashtags = hashtags,
                    category = category,
                    soundName = soundName,
                    videoUrl = videoUri,
                    thumbnailUrl = thumbPath,
                    durationSec = durationSec,
                    qualityLabel = qualityLabel,
                    onSuccess = {
                      onSuccess()
                      currentDestination = LoopDestination.HOME
                    },
                  )
                },
                onSaveDraft = { caption, hashtags, category, soundName, videoUri, durationSec, qualityLabel, onSuccess ->
                  feedViewModel.saveDraft(
                    caption = caption,
                    hashtags = hashtags,
                    category = category,
                    soundName = soundName,
                    localVideoUri = videoUri,
                    durationSec = durationSec,
                    qualityLabel = qualityLabel,
                    onSuccess = onSuccess,
                  )
                },
                onDeleteDraft = feedViewModel::deleteDraft,
                onUpdateVideoCaption = feedViewModel::updateVideoCaption,
                onDeleteVideo = feedViewModel::deleteVideo,
              )
            }

            LoopDestination.REWARDS -> {
              RewardsAndPlansScreen(
                userProfile = userProfile,
                privateInfo = privateInfo,
                walletState = walletState,
                transactionsState = walletTransactionsState,
                rechargeRequestsState = rechargeRequestsState,
                subscriptionsState = subscriptionsState,
                paymentsState = paymentsState,
                isBusy = isSessionBusy,
                initialShowPremium = rewardsShowPremium,
                onClaimDailyCheckIn = sessionViewModel::claimDailyCheckIn,
                onClaimRewardedAd = {
                  sessionViewModel.claimEngagementReward(
                    type = "ad_reward",
                    points = AdMobPolicyController.REWARDED_AD_POINTS,
                    title = "Voluntary Opt-In Rewarded Video",
                  )
                },
                onSubmitRecharge = sessionViewModel::submitMobileRecharge,
                onActivateSubscription = sessionViewModel::activateSubscription,
                onCancelSubscription = sessionViewModel::cancelSubscription,
              )
            }

            LoopDestination.PROFILE -> {
              ProfileAndCreatorScreen(
                userProfile = userProfile,
                privateInfo = privateInfo,
                myVideosState = myVideosState,
                bookmarksState = bookmarksState,
                watchHistoryState = watchHistoryState,
                monetizationAppsState = monetizationAppsState,
                notificationsState = notificationsState,
                blockedUsersState = blockedUsersState,
                isBusy = isSessionBusy,
                onUpdateProfile = sessionViewModel::updateProfile,
                onUpdateNotifPrefs = sessionViewModel::updateNotificationPrefs,
                onSubmitMonetization = sessionViewModel::submitMonetizationApplication,
                onMarkNotifRead = sessionViewModel::markNotificationRead,
                onUnblockUser = sessionViewModel::unblockUser,
                onDeleteAccount = {
                  sessionViewModel.deleteAccountData {
                    signOutUser(credentialManager, scope)
                  }
                },
                onSignOut = {
                  signOutUser(credentialManager, scope)
                },
              )
            }
          }
        }
      }
    }
  }
}
