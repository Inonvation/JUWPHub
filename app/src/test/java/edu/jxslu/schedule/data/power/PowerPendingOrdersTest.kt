package edu.jxslu.schedule.data.power

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 未支付订单解析（2026-12-14）。
 *
 * 这个接口返回的是**该账号所有收费项目**的订单：真机实测 `payid=4` 那批是
 * `feeitemlist[0].feeitemid=181「房间电费」`，`payid=63` 那批是 `401「一卡通充值」`。
 * 清理未支付单只该动电费那批；而 `status` 仍是最后一道闸——删单是写操作。
 */
class PowerPendingOrdersTest {

    private fun order(id: String, status: Int, feeItemId: Int?): String {
        val feeItem = if (feeItemId == null) {
            ""
        } else {
            ""","feeitemlist":[{"feeitemid":$feeItemId,"name":"x"}]"""
        }
        return """{"orderid":"$id","status":$status,"tranamt":10$feeItem}"""
    }

    private fun raw(vararg rows: String): String =
        """{"code":200,"msg":"success","orderList":[${rows.joinToString(",")}]}"""

    @Test
    fun onlyUnpaidElectricityOrdersAreReturned() {
        val json = raw(
            order("electric-unpaid", status = 0, feeItemId = 181),
            order("electric-paid", status = 1, feeItemId = 181),
            order("ykt-unpaid", status = 0, feeItemId = 401),
        )
        assertEquals(listOf("electric-unpaid"), PowerModels.parsePendingOrderIds(json))
    }

    @Test
    fun missingFeeItemIdIsKeptSoOldOrdersStillGetCleaned() {
        // 项目标识缺失（老数据 / 平台改版）时不排除：漏清会让新下单回 500
        val json = raw(
            order("no-feeitem", status = 0, feeItemId = null),
            order("ykt-unpaid", status = 0, feeItemId = 401),
        )
        assertEquals(listOf("no-feeitem"), PowerModels.parsePendingOrderIds(json))
    }

    @Test
    fun garbageRowsAreSkipped() {
        val json = """{"code":200,"orderList":[
            {"orderid":"no-status","tranamt":10},
            {"status":0,"feeitemlist":[{"feeitemid":181}]},
            {"orderid":"ok","status":0,"feeitemlist":[{"feeitemid":181}]}
        ]}"""
        assertEquals(listOf("ok"), PowerModels.parsePendingOrderIds(json))
    }

    @Test
    fun emptyOrBrokenResponseYieldsNothing() {
        assertEquals(emptyList<String>(), PowerModels.parsePendingOrderIds("""{"code":500,"msg":"未知异常"}"""))
        assertEquals(emptyList<String>(), PowerModels.parsePendingOrderIds("not json"))
    }
}
