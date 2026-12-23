package stevesaddons.components;

import vswe.stevesfactory.components.ConditionSettingChecker;
import vswe.stevesfactory.components.Setting;

/** The amounts of several big tanks or networks don't fit in the int of {@link ConditionSettingChecker}. */
public class AdvancedConditionSettingChecker extends ConditionSettingChecker {

    private final Setting setting;
    private long amount;

    public AdvancedConditionSettingChecker(Setting setting) {
        super(setting);
        this.setting = setting;
    }

    @Override
    public void addCount(int n) {
        amount += n;
    }

    @Override
    public boolean isTrue() {
        return !setting.isLimitedByAmount() || amount >= setting.getAmount();
    }
}
