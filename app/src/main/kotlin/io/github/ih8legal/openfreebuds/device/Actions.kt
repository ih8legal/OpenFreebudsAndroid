package io.github.ih8legal.openfreebuds.device

/** Route a gesture change to whichever handler owns that action. */
suspend fun HuaweiSession.setAction(id: ActionId, code: Int) {
    when (id) {
        ActionId.SWIPE -> handler<SwipeHandler>()?.set(code)
        ActionId.POWER -> handler<PowerButtonHandler>()?.set(code)
        ActionId.PINCH_PLAY_PAUSE, ActionId.PINCH_NEXT, ActionId.PINCH_PREV -> handler<PinchHandler>()?.set(id, code)
        ActionId.PINCH_CALL_ONCE, ActionId.PINCH_CALL_TWICE, ActionId.PINCH_HOLD_LEFT, ActionId.PINCH_HOLD_RIGHT ->
            handler<PinchExtHandler>()?.set(id, code)
        ActionId.LONG_LEGACY -> handler<LongTapLegacyHandler>()?.set(code)
        ActionId.LONG_LEFT,
        ActionId.LONG_RIGHT,
        ActionId.LONG_CALL,
        ActionId.NOISE_CYCLE_LEFT,
        ActionId.NOISE_CYCLE_RIGHT,
        -> handler<LongTapSplitHandler>()?.set(id, code)
        else -> handlers.filterIsInstance<TapHandler>().firstOrNull { it.handles(id) }?.set(id, code)
    }
}
