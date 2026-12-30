package info.genzj.yaime.settings

/**
 * Pure-Kotlin step model and auto-launch rules for the first-time Quick Setup Wizard.
 * Kept decoupled from Android Views so step transitions and launch conditions stay
 * unit-testable on the JVM.
 */
enum class SetupWizardStep(
    val stepNumber: Int,
    val title: String,
    val subtitle: String
) {
    CHOOSE_LAYOUT(
        stepNumber = 1,
        title = "选择中文键盘布局",
        subtitle = "选择偏好的中文输入方案（若跳过，默认使用 26 键全拼；随时可在设置中切换）"
    ),
    CHOOSE_THEME(
        stepNumber = 2,
        title = "选择键盘外观主题",
        subtitle = "点击下方配色立即预览并应用到键盘与设置界面"
    ),
    ENABLE_IME(
        stepNumber = 3,
        title = "在系统中启用 YaIME",
        subtitle = "开启系统输入法开关并将 YaIME 切换为当前键盘"
    ),
    READY(
        stepNumber = 4,
        title = "准备就绪",
        subtitle = "可在下方试打体验，或进入完整设置页面查看更多选项"
    );

    companion object {
        val TOTAL_STEPS: Int = entries.size

        fun fromIndex(index: Int): SetupWizardStep =
            entries.getOrElse(index.coerceIn(0, entries.lastIndex)) { CHOOSE_LAYOUT }
    }
}

object SetupWizardController {

    fun shouldAutoLaunchWizard(
        setupWizardCompleted: Boolean,
        setupState: ImeSetupState
    ): Boolean {
        return !setupWizardCompleted && setupState != ImeSetupState.ACTIVE
    }

    fun nextStep(current: SetupWizardStep): SetupWizardStep? {
        val idx = current.ordinal + 1
        return SetupWizardStep.entries.getOrNull(idx)
    }

    fun previousStep(current: SetupWizardStep): SetupWizardStep? {
        val idx = current.ordinal - 1
        return SetupWizardStep.entries.getOrNull(idx)
    }
}
