package io.github.safedecimal.decayingaftermath.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;

/** Native font, real medical screen, pointer and screenshots in a disposable test world. */
public final class OrganPanelClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        int originalScale = context.computeOnClient(c -> c.options.guiScale().get());
        String originalLanguage = context.computeOnClient(c -> c.getLanguageManager().getSelected());
        var reload = context.computeOnClient(c -> {
            c.options.languageCode = "ru_ru";
            c.getLanguageManager().setSelected("ru_ru");
            return c.reloadResourcePacks();
        });
        context.waitFor(c -> reload.isDone());
        reload.join();
        try (var world = context.worldBuilder().create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received());
            for (int scale : new int[]{1, 2}) {
                var screen = context.computeOnClient(c -> {
                    c.options.guiScale().set(scale);
                    c.resizeGui();
                    var inventory = new MedicalInventoryScreen(c.player);
                    c.gui.setScreen(inventory);
                    return inventory;
                });
                context.runOnClient(c -> {
                    var body = ClientMedicalState.snapshot();
                    if(field(screen,"selected")!=null)throw new AssertionError("Anatomy must be closed on opening the screen");
                    if(MedicalOrganOverlay.inspectedPart(body,-1,-1,null,MinecraftBodyRenderer.slim())!=null)
                        throw new AssertionError("Default cutaway must be hidden");
                    for (MedicalOrgan organ : MedicalOrgan.values()) {
                        double[] point = point(organ);
                        var parent = MinecraftBodyLayout.box(organ.part(), MinecraftBodyRenderer.slim());
                        if (!parent.contains(point[0], point[1])) throw new AssertionError(organ + " outside body");
                        float fit = (float) field(screen, "scale");
                        double screenX = (int) field(screen, "originX") + point[0] * fit;
                        double screenY = (int) field(screen, "originY") + point[1] * fit;
                        if (MedicalOrganOverlay.hover(body,
                                (screenX - (int) field(screen, "originX")) / fit,
                                (screenY - (int) field(screen, "originY")) / fit) != organ)
                            throw new AssertionError("Scaled pointer missed " + organ);
                        String title = Component.translatable(organ.titleKey()).getString();
                        if (title.equals(organ.titleKey()) || title.codePoints().noneMatch(cp -> cp >= 0x400 && cp <= 0x4ff))
                            throw new AssertionError("Missing Russian title for " + organ);
                        for (Component line : organ.tooltip(body)) {
                            if (line.getString().contains("abjection.organ.")) throw new AssertionError("Untranslated organ tooltip");
                            if (c.font.split(line, 240).isEmpty()) throw new AssertionError("Empty native font layout");
                        }
                    }
                    for(BodyPart part:BodyPart.values())for(Component line:MedicalInventoryScreen.muscleTooltip(part,body))
                        if(line.getString().contains("abjection."))throw new AssertionError("Untranslated muscle tooltip");
                    for(Component line:MedicalInventoryScreen.loadTooltip(body))
                        if(line.getString().contains("abjection."))throw new AssertionError("Untranslated load tooltip");
                });
                context.getInput().setCursorPos(4, 4);
                context.waitTicks(3);
                screenshot(context, "organs-scale-" + scale);
                for (MedicalOrgan organ : new MedicalOrgan[]{MedicalOrgan.BRAIN, MedicalOrgan.LEFT_LUNG,
                        MedicalOrgan.RIGHT_LUNG, MedicalOrgan.INTESTINES}) {
                    double[] cursor = context.computeOnClient(c -> {
                        var point = point(organ);
                        float fit = (float) field(screen, "scale");
                        return new double[]{
                                ((int) field(screen, "originX") + point[0] * fit) * c.getWindow().getScreenWidth() / screen.width,
                                ((int) field(screen, "originY") + point[1] * fit) * c.getWindow().getScreenHeight() / screen.height};
                    });
                    context.getInput().setCursorPos(cursor[0], cursor[1]);
                    context.waitTicks(4);
                    screenshot(context, "organ-" + organ.id() + "-scale-" + scale);
                }
                context.runOnClient(c->click(screen,110,75));
                context.getInput().setCursorPos(4,4);
                context.waitTicks(3);
                context.runOnClient(c->{
                    if(field(screen,"selected")!=BodyPart.TORSO)throw new AssertionError("Click must select torso");
                    if(MedicalOrganOverlay.inspectedPart(ClientMedicalState.snapshot(),-1,-1,
                            (BodyPart)field(screen,"selected"),MinecraftBodyRenderer.slim())!=BodyPart.TORSO)
                        throw new AssertionError("Explicit selection must stay open away from body");
                });
                screenshot(context,"anatomy-selected-scale-"+scale);
                context.runOnClient(c->click(screen,110,75));
                context.runOnClient(c->{if(field(screen,"selected")!=null)throw new AssertionError("Second click must close selection");});
                for(BodyPart part:new BodyPart[]{BodyPart.LEFT_ARM,BodyPart.RIGHT_ARM,BodyPart.LEFT_LEG,BodyPart.RIGHT_LEG}) {
                    double[] cursor=context.computeOnClient(c->{
                        var box=MinecraftBodyLayout.box(part,MinecraftBodyRenderer.slim());
                        float fit=(float)field(screen,"scale");
                        return new double[]{((int)field(screen,"originX")+(box.x()+box.width()*.5)*fit)*c.getWindow().getScreenWidth()/screen.width,
                                ((int)field(screen,"originY")+(box.y()+box.height()*.4)*fit)*c.getWindow().getScreenHeight()/screen.height};
                    });
                    context.getInput().setCursorPos(cursor[0],cursor[1]);context.waitTicks(3);
                    screenshot(context,"muscle-"+part.name().toLowerCase(java.util.Locale.ROOT)+"-scale-"+scale);
                }
                System.out.println("REAL_ORGAN_PANEL_PASS: gui_scale=" + scale + ";dimensions=" + screen.width + "x" + screen.height
                        + ";closed_by_default;selected_and_hovered_part_only;all_organs_inside_body;scaled_hover;ru_native_font;all_limb_muscles;load_tooltip");
                context.runOnClient(c -> c.gui.setScreen(null));
            }
        } finally {
            var restore = context.computeOnClient(c -> {
                c.options.guiScale().set(originalScale);
                c.resizeGui();
                c.options.languageCode = originalLanguage;
                c.getLanguageManager().setSelected(originalLanguage);
                return c.reloadResourcePacks();
            });
            context.waitFor(c -> restore.isDone());
            restore.join();
        }
    }

    private static void click(MedicalInventoryScreen screen,double x,double y) {
        float fit=(float)field(screen,"scale");
        var event=new MouseButtonEvent((int)field(screen,"originX")+x*fit,(int)field(screen,"originY")+y*fit,new MouseButtonInfo(1,0));
        screen.mouseClicked(event,false);screen.mouseReleased(event);
    }

    private static double[] point(MedicalOrgan organ) {
        var body = ClientMedicalState.snapshot();
        double[] result = null;
        int best = -1;
        for (int y = 20; y < 100; y++) for (int x = 94; x < 126; x++) {
            if (MedicalOrganOverlay.hover(body, x + .5, y + .5) != organ) continue;
            int nearby = 0;
            for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++)
                if (MedicalOrganOverlay.hover(body, x + dx + .5, y + dy + .5) == organ) nearby++;
            if (nearby > best) { best = nearby; result = new double[]{x + .5, y + .5}; }
        }
        if (result == null) throw new AssertionError("No visible hover pixel for " + organ);
        return result;
    }

    private static Object field(Object value, String name) {
        try {
            var field = value.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(value);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void screenshot(ClientGameTestContext context, String name) {
        try {
            Path out = Path.of(System.getProperty("medical.evidence", "verification/organ-panel"));
            Files.createDirectories(out);
            Files.copy(context.takeScreenshot(name), out.resolve(name + ".png"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception error) { throw new IllegalStateException(error); }
    }
}
