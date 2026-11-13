package com.example.steps.platform

import org.koin.core.module.Module

/**
 * Koin bindings of :platform (Clock, AppPaths, and later NotificationScheduler, FocusTimerSurface, DeviceInfo,
 * AppForegroundState, PurchaseRepository, …). One actual per platform; included by `commonModules()` in :shared.
 */
expect val platformModule: Module
