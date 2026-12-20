package com.younjin0520.sdk

interface CellCollector {

    suspend fun getSnapshot(): CellSnapshot
}