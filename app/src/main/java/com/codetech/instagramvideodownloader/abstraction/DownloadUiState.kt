package com.codetech.instagramvideodownloader.abstraction

data class DownloadUiState(
    val isLoading: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)