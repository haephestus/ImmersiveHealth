import com.example.bodysense.*;
import com.example.bodysense.client.*;
import java.util.EnumMap;
import net.minecraft.client.gui.GuiGraphics;

public class CheckMain {
    static String summary(EnumMap<Limb, LimbFeel> m, Limb l) {
        LimbFeel f = m.get(l);
        return l + "=" + f.kinds() + "/L" + f.level() + (f.wet() ? "/wet" : "");
    }

    public static void main(String[] args) {
        int failures = 0;
        for (DebugBodySource.Scenario s : DebugBodySource.Scenario.values()) {
            BodyTruth t = DebugBodySource.build(s);
            EnumMap<Limb, LimbFeel> m = PerceptionFilter.feel(t);
            System.out.println("== " + s);
            for (Limb l : Limb.values()) {
                System.out.println("   " + summary(m, l) + "  \"" + FeltText.describe(l, m.get(l), t.seed) + "\"");
            }
        }

        // Expectations that encode the design intent.
        BodyTruth shock = DebugBodySource.build(DebugBodySource.Scenario.SHOCK);
        EnumMap<Limb, LimbFeel> sm = PerceptionFilter.feel(shock);
        if (sm.get(Limb.RIGHT_LEG).has(Sensation.PAIN)) { System.out.println("FAIL: shock leg should not show pain"); failures++; }
        if (!FeltText.press(Limb.RIGHT_LEG, sm.get(Limb.RIGHT_LEG), shock.get(Limb.RIGHT_LEG)).contains("grind")) { System.out.println("FAIL: pressing should reveal the masked fracture"); failures++; }

        BodyTruth cold = DebugBodySource.build(DebugBodySource.Scenario.FREEZING);
        EnumMap<Limb, LimbFeel> cm = PerceptionFilter.feel(cold);
        if (!cm.get(Limb.RIGHT_ARM).has(Sensation.NUMB)) { System.out.println("FAIL: very cold arm should be numb"); failures++; }

        BodyTruth fall = DebugBodySource.build(DebugBodySource.Scenario.HARD_FALL);
        EnumMap<Limb, LimbFeel> fm = PerceptionFilter.feel(fall);
        if (!fm.get(Limb.LEFT_ARM).has(Sensation.PAIN) || fm.get(Limb.LEFT_ARM).level() != 3) { System.out.println("FAIL: fall arm should be level 3 pain"); failures++; }

        BodyTruth cut = DebugBodySource.build(DebugBodySource.Scenario.DEEP_CUT);
        if (!PerceptionFilter.feel(cut).get(Limb.LEFT_LEG).wet()) { System.out.println("FAIL: cut leg should feel wet"); failures++; }
        BodyTruth numbCut = DebugBodySource.build(DebugBodySource.Scenario.DEEP_CUT)
                .set(Limb.LEFT_LEG, TrueLimbState.NONE.withBleeding(0.8f).withNerve(0.9f));
        if (PerceptionFilter.feel(numbCut).get(Limb.LEFT_LEG).wet()) { System.out.println("FAIL: numb limb should not feel wetness"); failures++; }

        // Determinism: the same truth must always give the same feel (no flicker between refreshes).
        if (!PerceptionFilter.feel(fall).equals(PerceptionFilter.feel(fall))) { System.out.println("FAIL: perception must be deterministic"); failures++; }

        // Rendering smoke test: every limb in every scenario draws and leaves the pose stack balanced.
        for (DebugBodySource.Scenario s : DebugBodySource.Scenario.values()) {
            BodyTruth t = DebugBodySource.build(s);
            EnumMap<Limb, LimbFeel> m = PerceptionFilter.feel(t);
            GuiGraphics g = new GuiGraphics();
            for (Limb l : Limb.values()) {
                LimbRenderer.render(g, l, m.get(l), 123456L, l == Limb.TORSO);
            }
            if (g.pose().depth != 0 || g.fills == 0) { System.out.println("FAIL: render " + s); failures++; }
        }

        // Screen smoke test.
        DebugBodySource src = new DebugBodySource(DebugBodySource.Scenario.HARD_FALL);
        BodySenseScreen screen = new BodySenseScreen(src, new DebugBodySource.DebugHandler());
        try {
            var init = BodySenseScreen.class.getDeclaredMethod("init");
            init.setAccessible(true);
            init.invoke(screen);
            screen.tick();
            screen.render(new GuiGraphics(), 0, 0, 0f);
        } catch (Exception e) {
            e.printStackTrace();
            failures++;
        }

        System.out.println(failures == 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
