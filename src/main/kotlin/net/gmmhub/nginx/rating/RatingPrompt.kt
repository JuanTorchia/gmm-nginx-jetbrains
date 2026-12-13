package net.gmmhub.nginx.rating

import com.intellij.ide.BrowserUtil
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.notification.Notifications
import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import net.gmmhub.nginx.NginxLinks
import net.gmmhub.nginx.NginxNotifications
import java.time.Instant
import java.time.LocalDate

class RatingPromptState : BaseState() {
    var firstUseAt by property(0L)
    var lastUseDay by string()
    var useDays by property(0)
    var promptCount by property(0)
    var snoozedUntil by property(0L)
    var done by property(false)
}

/** Counts days with a successful use and, rarely, asks for a Marketplace rating or a GitHub star. */
@Service(Service.Level.APP)
@State(name = "NginxRatingPrompt", storages = [Storage("gmm-nginx.xml")])
class RatingPrompt : SimplePersistentStateComponent<RatingPromptState>(RatingPromptState()) {
    private var isFirstSession: Boolean? = null
    private var promptedThisSession = false

    @Synchronized
    fun onSuccessfulUse(project: Project) {
        if (project.isDisposed) return
        val now = Instant.now()
        if (isFirstSession == null) isFirstSession = state.firstUseAt == 0L
        // Diagnostics call this per finding: only the first use of a day can change anything.
        if (state.lastUseDay == LocalDate.now().toString()) return
        val updated = RatingPromptPolicy.recordUse(current(), now, LocalDate.now())
        store(updated)
        if (!RatingPromptPolicy.shouldPrompt(updated, isFirstSession == true, promptedThisSession, now)) return
        promptedThisSession = true
        show(project)
    }

    private fun show(project: Project) {
        var answered = false
        val notification = NginxNotifications.group().createNotification(
            "Is NGINX Config (GMM) useful to you? A Marketplace rating or a GitHub star helps other developers find it.",
            NotificationType.INFORMATION,
        )
        fun choose(answer: RatingAnswer, url: String? = null) {
            answered = true
            answer(answer)
            notification.expire()
            url?.let(BrowserUtil::browse)
        }
        notification
            .addAction(NotificationAction.createSimple("Rate") { choose(RatingAnswer.RATE, NginxLinks.REVIEWS) })
            .addAction(NotificationAction.createSimple("Star on GitHub") { choose(RatingAnswer.STAR, NginxLinks.REPOSITORY) })
            .addAction(NotificationAction.createSimple("Later") { choose(RatingAnswer.LATER) })
            .addAction(NotificationAction.createSimple("Don't ask again") { choose(RatingAnswer.NEVER) })
            .whenExpired { if (!answered) answer(RatingAnswer.DISMISSED) }
        Notifications.Bus.notify(notification, project)
    }

    @Synchronized
    fun answer(answer: RatingAnswer) {
        store(RatingPromptPolicy.applyAnswer(current(), answer, Instant.now()))
    }

    private fun current() = RatingState(
        firstUseAt = state.firstUseAt.takeIf { it > 0 }?.let(Instant::ofEpochMilli),
        lastUseDay = state.lastUseDay?.let(LocalDate::parse),
        useDays = state.useDays,
        promptCount = state.promptCount,
        snoozedUntil = state.snoozedUntil.takeIf { it > 0 }?.let(Instant::ofEpochMilli),
        done = state.done,
    )

    private fun store(value: RatingState) {
        state.firstUseAt = value.firstUseAt?.toEpochMilli() ?: 0L
        state.lastUseDay = value.lastUseDay?.toString()
        state.useDays = value.useDays
        state.promptCount = value.promptCount
        state.snoozedUntil = value.snoozedUntil?.toEpochMilli() ?: 0L
        state.done = value.done
    }

    companion object {
        fun getInstance(): RatingPrompt = service()
    }
}
