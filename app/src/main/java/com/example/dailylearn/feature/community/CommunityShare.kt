package com.example.dailylearn.feature.community

import android.content.Context
import android.content.Intent
import com.example.dailylearn.R

internal fun shareCommunityPost(context: Context, post: CommunityPost) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, post.title.trim())
        putExtra(Intent.EXTRA_TEXT, CommunityValidation.buildPublicShareText(post))
    }
    val chooser = Intent.createChooser(shareIntent, context.getString(R.string.viet_community_share_chooser))
    context.startActivity(chooser)
}
