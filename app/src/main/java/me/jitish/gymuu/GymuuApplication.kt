package me.jitish.gymuu

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import me.jitish.gymuu.data.routine.RoutineRepository

class GymuuApplication : Application() {
    // Final saves must outlive the activity ViewModel and share a writer with its successor.
    internal val routines by lazy { RoutineRepository(this, CoroutineScope(SupervisorJob() + Dispatchers.IO)) }
}
