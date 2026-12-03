package dev.kobbler.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.internal.MainDispatcherFactory
import kotlinx.coroutines.swing.Swing

/**
 * The app's main thread is Nucleus's Tao thread, whose Dispatchers.Main it installs. Compose UI
 * tests run on the AWT event thread instead, so there Dispatchers.Main must be that thread too.
 */
@OptIn(InternalCoroutinesApi::class)
class EdtMainDispatcherFactory : MainDispatcherFactory {
    // Above Nucleus's Tao factory (100), below kotlinx-coroutines-test's, so Dispatchers.setMain still works.
    override val loadPriority: Int = 1_000

    override fun createDispatcher(allFactories: List<MainDispatcherFactory>): MainCoroutineDispatcher = Dispatchers.Swing
}
