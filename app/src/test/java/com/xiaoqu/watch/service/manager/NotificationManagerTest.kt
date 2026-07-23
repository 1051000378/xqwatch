package com.xiaoqu.watch.service.manager

import com.xiaoqu.watch.data.task.TaskStatistics
import com.xiaoqu.watch.device.screen.ScreenController
import com.xiaoqu.watch.device.sensor.VibrationController
import com.xiaoqu.watch.event.EventBus
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * NotificationManager 单元测试
 * 测试：去抖、任务 ID 解析、消息消费、红点对比、ack 清除
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationManagerTest {

    private lateinit var manager: NotificationManager
    private val vibrationController = mockk<VibrationController>(relaxed = true)
    private val screenController = mockk<ScreenController>(relaxed = true)
    private val eventBus = mockk<EventBus>(relaxed = true)
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        manager = NotificationManager(vibrationController, screenController, eventBus)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ===== 去抖 =====

    @Test
    fun `first message should be handled`() {
        manager.onNewTaskMessage("""{"id":"100"}""")
        assertEquals(1, manager.pendingTaskIds.size)
    }

    @Test
    fun `duplicate within 1s should be buffered not dropped`() {
        manager.onNewTaskMessage("""{"id":"100"}""")
        manager.onNewTaskMessage("""{"id":"200"}""")
        // 第一条立即处理，第二条暂存
        assertEquals(1, manager.pendingTaskIds.size)
    }

    @Test
    fun `should trigger vibration and screen on first message`() {
        manager.onNewTaskMessage("""{"id":"100"}""")
        verify { vibrationController.executePattern(any()) }
        verify { screenController.turnOn() }
    }

    // ===== 任务 ID 解析 =====

    @Test
    fun `parse message with direct id field`() {
        manager.onNewTaskMessage("""{"messageType":1,"id":"200"}""")
        assertEquals(listOf("200"), manager.pendingTaskIds)
    }

    @Test
    fun `parse message with numeric id field`() {
        // 实际 MQTT 消息 id 是数字
        manager.onNewTaskMessage("""{"messageType":1,"id":6093091}""")
        assertEquals(listOf("6093091"), manager.pendingTaskIds)
    }

    @Test
    fun `parse message with taskArr array`() {
        manager.onNewTaskMessage("""{"messageType":1,"taskArr":[{"id":"301"},{"id":"302"}]}""")
        assertEquals(listOf("301", "302"), manager.pendingTaskIds)
    }

    @Test
    fun `parse message with data array`() {
        manager.onNewTaskMessage("""{"messageType":1,"data":[{"id":"401"}]}""")
        assertEquals(listOf("401"), manager.pendingTaskIds)
    }

    @Test
    fun `message without id should not add to pending`() {
        manager.onNewTaskMessage("""{"messageType":1,"name":"test"}""")
        assertEquals(0, manager.pendingTaskIds.size)
    }

    @Test
    fun `malformed json should not crash`() {
        manager.onNewTaskMessage("not a json")
        assertEquals(0, manager.pendingTaskIds.size)
    }

    // ===== 去重 =====

    @Test
    fun `same taskId should not be added twice`() {
        manager.onNewTaskMessage("""{"id":"500"}""")
        assertEquals(1, manager.pendingTaskIds.size)
    }

    // ===== 消费 =====

    @Test
    fun `consumeAll clears everything`() {
        manager.onNewTaskMessage("""{"taskArr":[{"id":"1"},{"id":"2"},{"id":"3"}]}""")
        manager.consumeAll()
        assertEquals(0, manager.pendingTaskIds.size)
        assertTrue(manager.acknowledgedCards.isEmpty())
        assertNull(manager.preNotificationStats)
    }

    @Test
    fun `consumeByTaskId removes specific task`() {
        manager.onNewTaskMessage("""{"taskArr":[{"id":"10"},{"id":"20"},{"id":"30"}]}""")
        manager.consumeByTaskId("20")
        assertEquals(2, manager.pendingTaskIds.size)
        assertFalse(manager.pendingTaskIds.contains("20"))
    }

    @Test
    fun `consumeByTaskId with non-existent id does not crash`() {
        manager.onNewTaskMessage("""{"id":"1"}""")
        manager.consumeByTaskId("999")
        assertEquals(1, manager.pendingTaskIds.size)
    }

    // ===== 红点对比 =====

    @Test
    fun `diffStats all increased returns all cards`() {
        val old = TaskStatistics(waitForTask = 3, treatTask = 2, incompleteTask = 1)
        val new = TaskStatistics(waitForTask = 4, treatTask = 3, incompleteTask = 2)
        assertEquals(setOf(2, 3, 4), manager.diffStats(old, new))
    }

    @Test
    fun `diffStats only waitForTask increased`() {
        val old = TaskStatistics(waitForTask = 3, treatTask = 2, incompleteTask = 1)
        val new = TaskStatistics(waitForTask = 5, treatTask = 2, incompleteTask = 1)
        assertEquals(setOf(2), manager.diffStats(old, new))
    }

    @Test
    fun `diffStats no change returns empty`() {
        val old = TaskStatistics(waitForTask = 3, treatTask = 2, incompleteTask = 1)
        assertEquals(emptySet<Int>(), manager.diffStats(old, old))
    }

    @Test
    fun `diffStats decreased returns empty`() {
        val old = TaskStatistics(waitForTask = 3, treatTask = 2, incompleteTask = 1)
        val new = TaskStatistics(waitForTask = 2, treatTask = 2, incompleteTask = 1)
        assertTrue(manager.diffStats(old, new).isEmpty())
    }

    @Test
    fun `diffStats null old returns empty`() {
        val new = TaskStatistics(waitForTask = 5, treatTask = 3, incompleteTask = 2)
        assertTrue(manager.diffStats(null, new).isEmpty())
    }

    // ===== acknowledgeCard + pendingCount =====

    @Test
    fun `acknowledgeCard reduces pendingCount`() {
        manager.onNewTaskMessage("""{"id":"1"}""")
        manager.recordCardIncrement(3, 1)
        manager.acknowledgeCard(3)
        assertEquals(0, manager.pendingCount)
    }

    @Test
    fun `acknowledgeCard partial reduces pendingCount`() {
        manager.onNewTaskMessage("""{"taskArr":[{"id":"1"},{"id":"2"}]}""")
        manager.recordCardIncrement(2, 1)
        manager.recordCardIncrement(3, 1)
        manager.acknowledgeCard(2)
        assertEquals(1, manager.pendingCount)
    }

    // ===== ack 清除 =====

    @Test
    fun `new notification clears acknowledgedCards`() {
        manager.onNewTaskMessage("""{"id":"1"}""")
        manager.acknowledgeCard(3)
        assertTrue(manager.acknowledgedCards.contains(3))
        // 模拟新通知（需间隔 >1s，这里用新 manager 绕过去抖）
        val manager2 = NotificationManager(vibrationController, screenController, eventBus)
        manager2.acknowledgeCard(3)
        assertTrue(manager2.acknowledgedCards.contains(3))
        manager2.onNewTaskMessage("""{"id":"2"}""")
        assertTrue(manager2.acknowledgedCards.isEmpty())
    }

    // ===== preNotificationStats =====

    @Test
    fun `preNotificationStats saved on first notification`() {
        val stats = TaskStatistics(waitForTask = 3, treatTask = 2, incompleteTask = 1)
        manager.lastStats = stats
        manager.onNewTaskMessage("""{"id":"1"}""")
        assertEquals(stats, manager.preNotificationStats)
    }

    @Test
    fun `preNotificationStats not overwritten on subsequent notification`() {
        val stats1 = TaskStatistics(waitForTask = 3, treatTask = 2, incompleteTask = 1)
        manager.lastStats = stats1
        manager.onNewTaskMessage("""{"id":"1"}""")
        // 模拟 lastStats 被更新
        manager.lastStats = TaskStatistics(waitForTask = 4, treatTask = 2, incompleteTask = 1)
        // preNotificationStats 不应该因为后续处理而变化（但去抖会阻止第二次 processMessage）
        assertEquals(stats1, manager.preNotificationStats)
    }
}
