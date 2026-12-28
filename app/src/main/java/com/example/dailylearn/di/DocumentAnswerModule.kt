package com.example.dailylearn.di

import com.example.dailylearn.feature.account.reader.data.HttpDocumentAnswer
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerRepository

internal fun provideDocumentAnswer(
    baseUrl: String,
    workspace: String,
    document: String,
    version: Int,
    language: String,
    emulator: Boolean,
    token: suspend () -> String?,
    checkScope: () -> Unit,
): DocumentAnswerRepository = HttpDocumentAnswer(baseUrl, workspace, document, version, language, emulator, token, checkScope)
