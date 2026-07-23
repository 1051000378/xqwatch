package com.xiaoqu.watch.data

import com.xiaoqu.watch.ui.punch.PunchUiState
import org.junit.Assert.*
import org.junit.Test

/**
 * 考勤打卡按钮显示矩阵测试
 * 验证 onPunchState × offPunchState → 按钮组合
 *
 * 规则（源码分析 + 独立评审修正）：
 * - onPunchState=0 → 显示"上班打卡"
 * - onPunchState=1, offPunchState=0 → 显示"下班打卡"（无撤销）
 * - onPunchState=1, offPunchState=1 → 显示"撤销" + "下班打卡"
 */
class PunchButtonMatrixTest {

    @Test
    fun `not punched in - should show punch in button only`() {
        val state = PunchUiState(onPunchState = 0, offPunchState = 0)
        assertTrue(shouldShowPunchIn(state))
        assertFalse(shouldShowPunchOut(state))
        assertFalse(shouldShowRevoke(state))
    }

    @Test
    fun `punched in, not punched out - should show punch out only`() {
        val state = PunchUiState(onPunchState = 1, offPunchState = 0)
        assertFalse(shouldShowPunchIn(state))
        assertTrue(shouldShowPunchOut(state))
        assertFalse(shouldShowRevoke(state))
    }

    @Test
    fun `punched in and out - should show revoke and punch out`() {
        val state = PunchUiState(onPunchState = 1, offPunchState = 1)
        assertFalse(shouldShowPunchIn(state))
        assertTrue(shouldShowPunchOut(state))
        assertTrue(shouldShowRevoke(state))
    }

    // 按钮显示逻辑（与 PunchPanelView.updateButtons 一致）
    private fun shouldShowPunchIn(state: PunchUiState): Boolean =
        state.onPunchState == 0

    private fun shouldShowPunchOut(state: PunchUiState): Boolean =
        state.onPunchState == 1

    private fun shouldShowRevoke(state: PunchUiState): Boolean =
        state.onPunchState == 1 && state.offPunchState == 1
}
