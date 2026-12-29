package edu.jxslu.schedule.ui.announcement

import android.content.Context
import android.content.Intent
import android.net.Uri
import edu.jxslu.schedule.domain.AnnouncementLinks
import edu.jxslu.schedule.domain.CampusNoticeRules
import edu.jxslu.schedule.startActivityOutsideApp

/** 只打开白名单内的链接；返回是否成功发起（失败只吞掉，调用方按需提示）。 */
internal fun openAnnouncementLink(context: Context, rawUrl: String): Boolean {
    val safe = AnnouncementLinks.sanitize(rawUrl) ?: return false
    return runCatching {
        context.startActivityOutsideApp(Intent(Intent.ACTION_VIEW, Uri.parse(safe)))
    }.isSuccess
}

/**
 * 校园通知的外链（学校各官网文章页）：只放行 `juwp.edu.cn` 及其子域。
 * 不能走 [openAnnouncementLink]——那条白名单只认 GitHub 仓库地址。
 */
internal fun openCampusNoticeLink(context: Context, rawUrl: String): Boolean {
    if (!CampusNoticeRules.isOfficialUrl(rawUrl)) return false
    return runCatching {
        context.startActivityOutsideApp(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
    }.isSuccess
}
