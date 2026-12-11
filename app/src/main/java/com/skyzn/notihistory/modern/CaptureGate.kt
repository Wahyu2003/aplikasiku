package com.skyzn.notihistory.modern

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object CaptureGate {
    private val mutex=Mutex()
    @Volatile var generation=0L
        private set
    suspend fun mutate(block:suspend ()->Unit)=mutex.withLock{
        generation++
        try{block()}finally{generation++}
    }
    suspend fun record(expected:Long,block:suspend ()->Unit)=mutex.withLock{
        if(expected==generation)block()
    }
}
