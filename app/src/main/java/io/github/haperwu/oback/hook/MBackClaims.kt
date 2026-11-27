package io.github.haperwu.oback.hook

/**
 * 触摸流归属管理。
 *
 * 同一个手势（以 `MotionEvent.downTime` 为标识）可能同时出现在三条通道上：
 *
 * - WINDOW：`NavigationBarFrame.dispatchTouchEvent`（导航栏窗口原始触摸）
 * - MONITOR：`SideGestureDetector.onMotionEventImpl`（输入监听，Android 17+ 才有）
 * - HANDLE：`OplusNavigationHandle.handleValidTouchEvent`（ColorOS 原生"轻触手柄返回"）
 *
 * 归属表用来回答两个问题：
 * 1. 这条流是否已经被模块接管（是则必须吞掉 ColorOS 原生实现，避免重复动作）；
 * 2. 这条流是否已被模块执行过动作（是则原生注入也必须被丢弃）。
 *
 * 全部访问都发生在主线程，无需额外同步。
 */
internal object MBackClaims {

    const val SOURCE_WINDOW = "window"
    const val SOURCE_MONITOR = "monitor"
    const val SOURCE_HANDLE = "handle"

    /** 最多保留的流数量，超出后按插入顺序淘汰，避免长时间运行内存增长。 */
    private const val MAX_STREAMS = 32

    private val owners = LinkedHashMap<Long, MutableSet<String>>()
    private val consumed = HashSet<Long>()

    fun claim(downTime: Long, source: String) {
        val set = owners.getOrPut(downTime) { LinkedHashSet() }
        set.add(source)
        while (owners.size > MAX_STREAMS) {
            val oldest = owners.keys.firstOrNull() ?: break
            if (oldest == downTime) break
            owners.remove(oldest)
            consumed.remove(oldest)
        }
    }

    fun owns(downTime: Long): Boolean = owners.containsKey(downTime)

    fun owns(downTime: Long, source: String): Boolean =
        owners[downTime]?.contains(source) == true

    /** 标记该流已被模块执行了动作。 */
    fun markConsumed(downTime: Long) {
        consumed.add(downTime)
        while (consumed.size > MAX_STREAMS) {
            val oldest = consumed.firstOrNull() ?: break
            consumed.remove(oldest)
        }
    }

    fun isConsumed(downTime: Long): Boolean = consumed.contains(downTime)

    fun release(downTime: Long) {
        owners.remove(downTime)
        consumed.remove(downTime)
    }

    fun clear() {
        owners.clear()
        consumed.clear()
    }
}
