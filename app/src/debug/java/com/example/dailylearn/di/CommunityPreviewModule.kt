package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.data.CommunityPreviewDatabase
import com.example.dailylearn.feature.community.data.LocalCommunityPreviewPosts
import com.example.dailylearn.feature.community.domain.CommunityPostRepository

internal fun provideCommunityPreviewPosts(
    context: Context,
    activeSession: () -> StudySession?,
): CommunityPostRepository = LocalCommunityPreviewPosts(CommunityPreviewDatabase.get(context).posts(), activeSession)
