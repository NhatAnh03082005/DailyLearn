package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.feature.account.reader.data.LocalReaderNotes
import com.example.dailylearn.feature.account.reader.data.ReaderNotesDatabase
import com.example.dailylearn.feature.account.reader.domain.ReaderNotes

internal fun provideReaderNotes(context: Context): ReaderNotes =
    LocalReaderNotes(ReaderNotesDatabase.get(context).notes())
