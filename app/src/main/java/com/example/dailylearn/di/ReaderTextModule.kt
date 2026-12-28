package com.example.dailylearn.di

import com.example.dailylearn.feature.account.reader.PdfPageOcr
import com.example.dailylearn.feature.account.reader.data.MlKitPdfPageOcr

internal fun providePdfPageOcr(): PdfPageOcr = MlKitPdfPageOcr()
