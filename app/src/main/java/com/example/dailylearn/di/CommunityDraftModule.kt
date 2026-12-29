package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.feature.community.data.CommunityDraftDatabase
import com.example.dailylearn.feature.community.data.LocalCommunityDraftInbox

internal fun provideCommunityDraftInbox(context: Context, signedInUserId: () -> String?): CommunityDraftInbox =
    LocalCommunityDraftInbox(CommunityDraftDatabase.get(context).drafts(), signedInUserId)
