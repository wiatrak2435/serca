package pl.serca;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class SercaHud implements ClientModInitializer {
    // Zasieg w blokach, z ktorego widac serca
    private static final double ZASIEG = 32.0;

    // Pozycja wzgledem srodka ekranu i rozmiar
    private static double posX = 0;
    private static double posY = 16;
    private static float skala = 1.0f;

    private static final Identifier PUSTE = heart("container");
    private static final Identifier PELNE = heart("full");
    private static final Identifier POLOWA = heart("half");
    private static final Identifier ZOLTE = heart("absorbing_full");
    private static final Identifier ZOLTE_POLOWA = heart("absorbing_half");

    // Brak wypychania (klawisz K), dziala tylko na singlu
    private static volatile boolean bezPchania = false;

    public static boolean bezPchaniaAktywne() {
        return bezPchania && Minecraft.getInstance().isSingleplayer();
    }

    private static Identifier heart(String name) {
        return Identifier.withDefaultNamespace("hud/heart/" + name);
    }

    @Override
    public void onInitializeClient() {
        wczytaj();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("serca_hud", "serca"), SercaHud::render);

        KeyMapping.Category kategoria = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("serca_hud", "serca"));
        KeyMapping klawisz = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Edytuj serca", InputConstants.Type.KEYSYM, InputConstants.KEY_H, kategoria));

        KeyMapping klawiszPchania = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Brak wypychania", InputConstants.Type.KEYSYM, InputConstants.KEY_K, kategoria));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            // poza singlem (serwer, LAN) funkcja sama sie wylacza
            if (!mc.isSingleplayer()) bezPchania = false;

            while (klawiszPchania.consumeClick()) {
                if (mc.player == null) continue;
                if (!mc.isSingleplayer()) {
                    mc.player.displayClientMessage(Component.literal("Brak wypychania dziala tylko na singlu"), true);
                    continue;
                }
                bezPchania = !bezPchania;
                mc.player.displayClientMessage(Component.literal(
                        "Brak wypychania: " + (bezPchania ? "WLACZONE" : "WYLACZONE")), true);
            }
            while (klawisz.consumeClick()) {
                if (mc.screen == null) mc.setScreen(new Edytor());
            }
        });
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (mc.screen instanceof Edytor) return;

        Player cel = znajdzCel(mc, delta.getGameTimeDeltaPartialTick(false));
        if (cel == null) return;

        rysuj(g, cel.getDisplayName(),
                (int) Math.ceil(cel.getHealth()),
                (int) Math.ceil(cel.getMaxHealth()),
                (int) Math.ceil(cel.getAbsorptionAmount()));
    }

    private static void rysuj(GuiGraphics g, Component nick, int zdrowie, int maks, int zolte) {
        int czerwoneSloty = (maks + 1) / 2;
        int sloty = czerwoneSloty + (zolte + 1) / 2;

        g.pose().pushMatrix();
        g.pose().translate((float) (g.guiWidth() / 2 + posX), (float) (g.guiHeight() / 2 + posY));
        g.pose().scale(skala, skala);

        g.drawCenteredString(Minecraft.getInstance().font, nick, 0, 0, 0xFFFFFFFF);

        int lewo = -(Math.min(sloty, 10) * 8 + 1) / 2;
        for (int i = 0; i < sloty; i++) {
            int x = lewo + (i % 10) * 8;
            // pierwszy rzad na dole, zolte nad czerwonymi
            int y = 12 + ((sloty - 1) / 10 - i / 10) * 10;
            serce(g, PUSTE, x, y);

            boolean czerwone = i < czerwoneSloty;
            int punkty = czerwone ? zdrowie - i * 2 : zolte - (i - czerwoneSloty) * 2;
            if (punkty >= 2) serce(g, czerwone ? PELNE : ZOLTE, x, y);
            else if (punkty == 1) serce(g, czerwone ? POLOWA : ZOLTE_POLOWA, x, y);
        }

        g.pose().popMatrix();
    }

    private static void serce(GuiGraphics g, Identifier sprite, int x, int y) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 9, 9);
    }

    // Gracz na celowniku; sciany zaslaniaja, niewidzialni sa pomijani
    private static Player znajdzCel(Minecraft mc, float partial) {
        Vec3 start = mc.player.getEyePosition(partial);
        Vec3 kierunek = mc.player.getViewVector(partial);
        Vec3 koniec = start.add(kierunek.scale(ZASIEG));

        HitResult blok = mc.level.clip(new ClipContext(start, koniec,
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (blok.getType() != HitResult.Type.MISS) koniec = blok.getLocation();

        AABB obszar = mc.player.getBoundingBox()
                .expandTowards(kierunek.scale(ZASIEG)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.player, start, koniec, obszar,
                e -> e instanceof Player && !e.isSpectator() && !e.isInvisibleTo(mc.player),
                start.distanceToSqr(koniec));

        return hit == null ? null : (Player) hit.getEntity();
    }

    private static Path plik() {
        return FabricLoader.getInstance().getConfigDir().resolve("serca_hud.properties");
    }

    private static void wczytaj() {
        if (!Files.exists(plik())) return;
        try (Reader r = Files.newBufferedReader(plik())) {
            Properties p = new Properties();
            p.load(r);
            posX = Double.parseDouble(p.getProperty("x", "0"));
            posY = Double.parseDouble(p.getProperty("y", "16"));
            skala = Float.parseFloat(p.getProperty("skala", "1.0"));
        } catch (IOException | NumberFormatException e) {
            System.err.println("[Serca HUD] Nie mozna wczytac ustawien: " + e);
        }
    }

    private static void zapisz() {
        Properties p = new Properties();
        p.setProperty("x", Double.toString(posX));
        p.setProperty("y", Double.toString(posY));
        p.setProperty("skala", Float.toString(skala));
        try (Writer w = Files.newBufferedWriter(plik())) {
            p.store(w, "Serca HUD");
        } catch (IOException e) {
            System.err.println("[Serca HUD] Nie mozna zapisac ustawien: " + e);
        }
    }

    // Ekran edycji: przeciaganie myszka, rozmiar, reset
    private static class Edytor extends Screen {
        Edytor() {
            super(Component.literal("Edycja serc"));
        }

        @Override
        protected void init() {
            int x = width / 2;
            int y = height - 28;
            addRenderableWidget(Button.builder(Component.literal("Mniejsze"),
                    b -> skala = Math.max(0.5f, skala - 0.25f)).bounds(x - 154, y, 74, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Wieksze"),
                    b -> skala = Math.min(3.0f, skala + 0.25f)).bounds(x - 76, y, 74, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
                posX = 0;
                posY = 16;
                skala = 1.0f;
            }).bounds(x + 2, y, 74, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Gotowe"),
                    b -> onClose()).bounds(x + 80, y, 74, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            g.drawCenteredString(font, "Przeciagnij myszka, aby przesunac serca", width / 2, 10, 0xFFFFFFFF);
            rysuj(g, Component.literal("Przeciwnik"), 17, 20, 4);
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
            if (event.button() == 0) {
                posX += dx;
                posY += dy;
                return true;
            }
            return super.mouseDragged(event, dx, dy);
        }

        @Override
        public void onClose() {
            zapisz();
            super.onClose();
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
