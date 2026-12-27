package dev.wise.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public class WiseClient implements ClientModInitializer {

    static final Random RNG = new Random();
    static KeyMapping openKey, trigKey, aimKey;
    static boolean errorLogged = false;

    @Override
    public void onInitializeClient() {
        Cfg.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("wiseclient", "main"));
        openKey = new KeyMapping("key.wiseclient.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, cat);
        KeyMappingHelper.registerKeyMapping(openKey);
        // Toggle binds start unbound; set or clear them from the WiseClient GUI.
        trigKey = new KeyMapping("key.wiseclient.trigger", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), cat);
        aimKey = new KeyMapping("key.wiseclient.aim", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), cat);
        KeyMappingHelper.registerKeyMapping(trigKey);
        KeyMappingHelper.registerKeyMapping(aimKey);

        // Tick-only: nothing runs per rendered frame, so there is no FPS cost.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                while (openKey.consumeClick()) {
                    if (mc.screen == null) mc.setScreen(new WiseScreen());
                }
                if (mc.player == null || mc.level == null || mc.gameMode == null) return;
                if (mc.screen != null) return;
                while (trigKey.consumeClick()) {
                    Cfg.I.trigEnabled = !Cfg.I.trigEnabled;
                    Cfg.save();
                }
                while (aimKey.consumeClick()) {
                    Cfg.I.aimEnabled = !Cfg.I.aimEnabled;
                    Cfg.save();
                }
                Aim.tick(mc);
                Trigger.tick(mc);
            } catch (Throwable t) {
                if (!errorLogged) {
                    errorLogged = true;
                    t.printStackTrace();
                }
            }
        });
    }

    // ------------------------------------------------------------------ config

    public static final class Cfg {
        static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        static Cfg I = new Cfg();

        // ---- Triggerbot (defaults = legit preset)
        public boolean trigEnabled = false;
        public int trigActivation = 1;        // 0 always, 1 hold attack
        public int trigWeapon = 1;            // 0 any, 1 sword/axe, 2 sword, 3 axe
        public boolean trigPlayersOnly = true;
        public boolean trigSkipUsing = true;
        public boolean trigVisible = true;
        public boolean trigCooldownCheck = true;
        public boolean trigInvisible = false;
        public boolean trigTeams = true;
        public boolean trigCreative = true;
        public int trigCritMode = 3;          // 0 off, 1 crit, 2 sprint, 3 smart
        public double trigReach = 2.95;
        public double trigMinDelay = 45;
        public double trigMaxDelay = 115;
        public double trigMaxCps = 13;
        public double trigHitChance = 96;
        public double trigHurtGate = 5;       // attack only when target hurtTime <= this (10 = off)
        public double trigCondTimeout = 180;  // ms before crit/sprint condition is waived (0 = never)
        public double trigCdMin = 0.90;
        public double trigCdMax = 0.99;

        // ---- Aim assist (defaults = legit preset)
        public boolean aimEnabled = false;
        public int aimActivation = 1;         // 0 always, 1 hold attack
        public int aimWeapon = 1;
        public boolean aimPlayersOnly = true;
        public boolean aimVisible = true;
        public boolean aimInvisible = false;
        public boolean aimTeams = true;
        public boolean aimCreative = true;
        public boolean aimSticky = true;
        public boolean aimStopOnTarget = false;
        public int aimPriority = 0;           // 0 crosshair, 1 distance, 2 health
        public int aimPoint = 0;              // 0 nearest, 1 body, 2 head
        public double aimRange = 4.2;
        public double aimFov = 60;
        public double aimStrength = 0.32;
        public double aimMaxSpeed = 11;
        public double aimVertical = 0.45;
        public double aimJitter = 0.3;
        public double aimDropout = 6;
        public double aimMargin = 0.08;
        public double aimEngageDelay = 50;
        public double aimRamp = 3;

        void trigLegit() {
            trigActivation = 1; trigWeapon = 1; trigPlayersOnly = true; trigSkipUsing = true;
            trigVisible = true; trigCooldownCheck = true; trigInvisible = false; trigTeams = true;
            trigCreative = true; trigCritMode = 3; trigReach = 2.95; trigMinDelay = 45; trigMaxDelay = 115;
            trigMaxCps = 13; trigHitChance = 96; trigHurtGate = 5; trigCondTimeout = 180;
            trigCdMin = 0.90; trigCdMax = 0.99;
        }

        void trigBlatant() {
            trigActivation = 0; trigWeapon = 0; trigPlayersOnly = true; trigSkipUsing = false;
            trigVisible = false; trigCooldownCheck = true; trigInvisible = true; trigTeams = true;
            trigCreative = false; trigCritMode = 0; trigReach = 3.5; trigMinDelay = 0; trigMaxDelay = 0;
            trigMaxCps = 20; trigHitChance = 100; trigHurtGate = 10; trigCondTimeout = 0;
            trigCdMin = 0.9; trigCdMax = 0.92;
        }

        void aimLegit() {
            aimActivation = 1; aimWeapon = 1; aimPlayersOnly = true; aimVisible = true; aimInvisible = false;
            aimTeams = true; aimCreative = true; aimSticky = true; aimStopOnTarget = false; aimPriority = 0;
            aimPoint = 0; aimRange = 4.2; aimFov = 60; aimStrength = 0.32; aimMaxSpeed = 11; aimVertical = 0.45;
            aimJitter = 0.3; aimDropout = 6; aimMargin = 0.08; aimEngageDelay = 50; aimRamp = 3;
        }

        void aimBlatant() {
            aimActivation = 0; aimWeapon = 0; aimPlayersOnly = true; aimVisible = false; aimInvisible = true;
            aimTeams = true; aimCreative = false; aimSticky = false; aimStopOnTarget = false; aimPriority = 0;
            aimPoint = 1; aimRange = 6.0; aimFov = 180; aimStrength = 0.7; aimMaxSpeed = 40; aimVertical = 1.0;
            aimJitter = 0.0; aimDropout = 0; aimMargin = 0.0; aimEngageDelay = 0; aimRamp = 0;
        }

        static Path path() {
            return FabricLoader.getInstance().getConfigDir().resolve("wiseclient.json");
        }

        static void load() {
            try {
                Path p = path();
                if (Files.exists(p)) {
                    Cfg c = GSON.fromJson(Files.readString(p), Cfg.class);
                    if (c != null) I = c;
                }
            } catch (Throwable t) {
                I = new Cfg();
            }
        }

        static void save() {
            try {
                Files.writeString(path(), GSON.toJson(I));
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    static final String[] WEAPON_NAMES = {"Any", "Sword/Axe", "Sword", "Axe"};

    static boolean weaponOk(Player p, int mode) {
        if (mode == 0) return true;
        var s = p.getMainHandItem();
        boolean sword = s.is(ItemTags.SWORDS);
        boolean axe = s.is(ItemTags.AXES);
        return switch (mode) {
            case 1 -> sword || axe;
            case 2 -> sword;
            default -> axe;
        };
    }

    static boolean validTarget(Player self, Entity e, boolean playersOnly, boolean invisible,
                               boolean teams, boolean creative) {
        if (e == self || !(e instanceof LivingEntity le)) return false;
        if (!le.isAlive() || le.isSpectator()) return false;
        if (playersOnly && !(e instanceof Player)) return false;
        if (!invisible && e.isInvisible()) return false;
        if (teams && self.isAlliedTo(e)) return false;
        if (creative && e instanceof Player p && p.isCreative()) return false;
        return true;
    }

    /** Crit conditions (1.9+): falling, airborne, not sprinting, not climbing/swimming/riding. */
    static boolean critReady(Player p) {
        return !p.onGround() && p.getDeltaMovement().y < 0.0 && !p.isSprinting()
                && !p.isInWater() && !p.onClimbable() && !p.isPassenger();
    }

    /** In 1.9+ a crit and a sprint-hit are mutually exclusive, so "smart" takes whichever applies now. */
    static boolean condOk(Player p, int mode) {
        return switch (mode) {
            case 1 -> critReady(p);
            case 2 -> p.isSprinting();
            case 3 -> critReady(p) || p.isSprinting();
            default -> true;
        };
    }

    static Vec3 clampTo(AABB b, Vec3 v) {
        return new Vec3(Mth.clamp(v.x, b.minX, b.maxX), Mth.clamp(v.y, b.minY, b.maxY), Mth.clamp(v.z, b.minZ, b.maxZ));
    }

    // ------------------------------------------------------------------ triggerbot

    static final class Trigger {
        static Entity last;
        static long armedAt = -1;
        static long nextAllowed = 0;
        static long condSince = -1;
        static double cooldownNeeded = 0.93;
        static int streak = 0;
        static int streakBreakAt = 5 + RNG.nextInt(5);
        static long sessionStart = System.currentTimeMillis();

        static void reset() {
            last = null;
            armedAt = -1;
            condSince = -1;
        }

        /**
         * Bursty, drifting reaction model instead of a single flat distribution. A flat
         * Gaussian clamped to [min,max] is exactly what a consistency check (std-dev of
         * inter-click intervals) catches fast, because every delay lands in the same narrow
         * band forever. This adds: a slow session-long drift, an occasional longer hesitation,
         * and a periodic "streak break" where a run of fast hits is followed by a real pause.
         */
        static double delay() {
            Cfg c = Cfg.I;
            double lo = Math.min(c.trigMinDelay, c.trigMaxDelay);
            double hi = Math.max(c.trigMinDelay, c.trigMaxDelay);
            if (hi <= 0) return 0;
            double mid = (lo + hi) / 2.0;
            double spread = (hi - lo) / 3.2;

            double elapsedMin = (System.currentTimeMillis() - sessionStart) / 60000.0;
            double drift = 1.0 + 0.12 * Math.sin(elapsedMin * 0.7 + 1.3);

            double v = mid * drift + RNG.nextGaussian() * spread;
            if (RNG.nextDouble() < 0.1) v += 60 + RNG.nextDouble() * 160; // occasional hesitation
            return Mth.clamp(v, lo, hi * 1.6);
        }

        /** Extra pause after a streak of consecutive hits, so CPS isn't flat forever. */
        static long streakPause() {
            streak++;
            if (streak >= streakBreakAt) {
                streak = 0;
                streakBreakAt = 5 + RNG.nextInt(6);
                return 160 + (long) (RNG.nextDouble() * 260);
            }
            return 0;
        }

        static void tick(Minecraft mc) {
            Cfg c = Cfg.I;
            Player me = mc.player;
            if (!c.trigEnabled) { reset(); return; }
            if (c.trigActivation == 1 && !mc.options.keyAttack.isDown()) { reset(); return; }
            if (!(mc.hitResult instanceof EntityHitResult hit)) { reset(); return; }

            Entity t = hit.getEntity();
            if (!validTarget(me, t, c.trigPlayersOnly, c.trigInvisible, c.trigTeams, c.trigCreative)) { reset(); return; }
            if (!weaponOk(me, c.trigWeapon)) return;
            if (c.trigSkipUsing && me.isUsingItem()) return;
            if (hit.getLocation().distanceTo(me.getEyePosition()) > c.trigReach) return;
            if (c.trigVisible && !me.hasLineOfSight(t)) return;
            if (t instanceof LivingEntity le && le.hurtTime > Math.round(c.trigHurtGate)) return;

            long now = System.currentTimeMillis();
            if (t != last) {
                last = t;
                armedAt = now + (long) delay();
                condSince = -1;
            }
            if (now < armedAt || now < nextAllowed) return;
            if (c.trigCooldownCheck && me.getAttackStrengthScale(0.0F) < cooldownNeeded) return;

            if (!condOk(me, c.trigCritMode)) {
                if (condSince < 0) condSince = now;
                if (c.trigCondTimeout <= 0 || now - condSince < c.trigCondTimeout) return;
            }

            if (RNG.nextDouble() * 100.0 > c.trigHitChance) {
                armedAt = now + (long) delay();
                return;
            }

            mc.gameMode.attack(me, t);
            me.swing(InteractionHand.MAIN_HAND);

            condSince = -1;
            double cps = Math.max(1.0, c.trigMaxCps);
            nextAllowed = now + (long) (1000.0 / cps * (0.95 + RNG.nextDouble() * 0.3)) + streakPause();
            double lo = Math.min(c.trigCdMin, c.trigCdMax), hi = Math.max(c.trigCdMin, c.trigCdMax);
            cooldownNeeded = lo + RNG.nextDouble() * (hi - lo);
            armedAt = now + (long) delay();
        }
    }

    // ------------------------------------------------------------------ aim assist

    static final class Aim {
        static Entity target;
        static long acquiredAt;
        static int ticksOn;

        static void reset() {
            target = null;
            ticksOn = 0;
        }

        static void tick(Minecraft mc) {
            Cfg c = Cfg.I;
            Player me = mc.player;
            if (!c.aimEnabled) { reset(); return; }
            if (c.aimActivation == 1 && !mc.options.keyAttack.isDown()) { reset(); return; }
            if (!weaponOk(me, c.aimWeapon)) { reset(); return; }

            Vec3 eye = me.getEyePosition();
            Vec3 look = me.getViewVector(1.0F);
            double range = c.aimRange;

            List<Entity> list = mc.level.getEntities(me, me.getBoundingBox().inflate(range + 1.0),
                    e -> validTarget(me, e, c.aimPlayersOnly, c.aimInvisible, c.aimTeams, c.aimCreative));

            Entity best = null;
            double bestScore = Double.MAX_VALUE, bestAng = 0, bYaw = 0, bPitch = 0;

            for (Entity e : list) {
                AABB box = e.getBoundingBox();
                double m = Math.min(c.aimMargin, Math.min(box.getXsize(), box.getYsize()) / 3.0);
                AABB in = box.deflate(Math.max(0.0, m));
                Vec3 center = in.getCenter();
                Vec3 p;
                if (c.aimPoint == 0) {
                    Vec3 ray = eye.add(look.scale(eye.distanceTo(center)));
                    p = clampTo(in, ray);
                } else if (c.aimPoint == 1) {
                    p = center;
                } else {
                    p = clampTo(in, new Vec3(center.x, e.getEyeY(), center.z));
                }

                double dist = eye.distanceTo(p);
                if (dist > range) continue;
                if (c.aimVisible && !me.hasLineOfSight(e)) continue;

                double dx = p.x - eye.x, dy = p.y - eye.y, dz = p.z - eye.z;
                double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
                double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                double dYaw = Mth.wrapDegrees(yaw - me.getYRot());
                double dPitch = pitch - me.getXRot();
                double ang = Math.hypot(dYaw, dPitch);
                if (ang > c.aimFov / 2.0) continue;

                double score;
                if (c.aimPriority == 1) score = dist;
                else if (c.aimPriority == 2) score = (e instanceof LivingEntity le) ? le.getHealth() : 0.0;
                else score = ang;
                if (c.aimSticky && e == target) score -= 1.0e6;

                if (score < bestScore) {
                    bestScore = score;
                    best = e;
                    bestAng = ang;
                    bYaw = dYaw;
                    bPitch = dPitch;
                }
            }

            if (best == null) { reset(); return; }

            long now = System.currentTimeMillis();
            if (best != target) {
                target = best;
                acquiredAt = now;
                ticksOn = 0;
            }
            ticksOn++;
            if (now - acquiredAt < c.aimEngageDelay) return;
            if (bestAng < 0.03) return;
            if (RNG.nextDouble() * 100.0 < c.aimDropout) return;
            if (c.aimStopOnTarget && mc.hitResult instanceof EntityHitResult h && h.getEntity() == best) return;

            // Proportional homing: close a fraction of the remaining angle every tick, ramped in on
            // acquisition and capped per tick. No quantization to pixel/sensitivity steps - that was
            // the cause of the stutter, and it also produced an obviously mechanical rotation pattern.
            double ramp = c.aimRamp > 0 ? Math.min(1.0, ticksOn / c.aimRamp) : 1.0;
            double vary = (0.82 + RNG.nextDouble() * 0.36) * ramp;
            double sy = bYaw * c.aimStrength * vary;
            double sp = bPitch * c.aimStrength * vary * c.aimVertical;

            double mag = Math.hypot(sy, sp);
            double cap = c.aimMaxSpeed * (0.85 + RNG.nextDouble() * 0.3);
            if (mag > cap) {
                sy *= cap / mag;
                sp *= cap / mag;
            }

            sy += RNG.nextGaussian() * c.aimJitter * 0.6;
            sp += RNG.nextGaussian() * c.aimJitter * 0.4;

            if (Math.hypot(sy, sp) < 0.01) return;

            // Player.turn(y, x) takes raw mouse-delta units, not degrees: internally it does
            // setYRot(yRot + y * sensFactor * 0.15). Feeding it degrees directly gets crushed
            // down by that factor, which is why it barely moved. Convert our desired degree
            // deltas into that unit, but keep them as doubles - no rounding - so the motion
            // stays continuous instead of stepping, which is what caused the stutter.
            double sens = mc.options.sensitivity().get();
            double f = sens * 0.6 + 0.2;
            double sensFactor = f * f * f * 8.0;
            double unit = sensFactor * 0.15;
            me.turn(sy / unit, sp / unit);
        }
    }

    // ------------------------------------------------------------------ gui (plain vanilla widgets)
    //
    // 26.2 overhauled the GUI rendering pipeline (GuiGraphics -> GuiGraphicsExtractor, different
    // override method names on buttons/screens). Without a decompiled 26.2 jar to check the exact
    // new signatures against, custom-painted widgets are a guessing game that costs a failed build
    // each wrong guess. This sticks to plain vanilla Button/AbstractSliderButton rendering, which
    // doesn't touch any of that and is proven to compile. Tooltips (hover text) still work - they're
    // just a Component stored on the widget, not something that needs the render pipeline directly.

    static Tooltip tip(String s) {
        return Tooltip.create(Component.literal(s));
    }

    static final class Slider extends AbstractSliderButton {
        private final String label;
        private final double min, max;
        private final int dec;
        private final DoubleConsumer set;

        Slider(int x, int y, int w, String label, double min, double max, int dec, double cur, DoubleConsumer set, String help) {
            super(x, y, w, 20, Component.empty(), Mth.clamp((cur - min) / (max - min), 0.0, 1.0));
            this.label = label;
            this.min = min;
            this.max = max;
            this.dec = dec;
            this.set = set;
            if (help != null) setTooltip(tip(help));
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            double v = min + (max - min) * this.value;
            setMessage(Component.literal(label + ": " + String.format("%." + dec + "f", v)));
        }

        @Override
        protected void applyValue() {
            set.accept(min + (max - min) * this.value);
        }
    }

    interface Maker {
        AbstractWidget make(int x, int y, int w);
    }

    static final class WiseScreen extends Screen {
        private int tab = 0;
        private int page = 0;
        private KeyMapping listening = null;

        WiseScreen() {
            super(Component.literal("WiseClient"));
        }

        @Override
        protected void init() {
            rebuild();
        }

        private Component bindLabel(KeyMapping km) {
            if (listening == km) return Component.literal("Press a key (Esc clears)");
            return Component.literal("Bind: ").append(km.isUnbound() ? Component.literal("None") : km.getTranslatedKeyMessage());
        }

        private Maker bind(KeyMapping km) {
            return (x, y, w) -> {
                Button b = Button.builder(bindLabel(km), btn -> {
                    listening = km;
                    btn.setMessage(bindLabel(km));
                }).bounds(x, y, w, 20).build();
                b.setTooltip(tip("Keybind that toggles this module on/off mid-fight. Click, press a key, or press Esc/Backspace to clear it."));
                return b;
            };
        }

        private static Maker tgl(String label, BooleanSupplier get, Consumer<Boolean> set, String help) {
            return (x, y, w) -> {
                Button b = Button.builder(Component.literal(label + ": " + (get.getAsBoolean() ? "ON" : "OFF")), btn -> {
                    boolean nv = !get.getAsBoolean();
                    set.accept(nv);
                    btn.setMessage(Component.literal(label + ": " + (nv ? "ON" : "OFF")));
                }).bounds(x, y, w, 20).build();
                if (help != null) b.setTooltip(tip(help));
                return b;
            };
        }

        private static Maker cyc(String label, String[] names, IntSupplier get, IntConsumer set, String help) {
            return (x, y, w) -> {
                Button b = Button.builder(Component.literal(label + ": " + names[get.getAsInt() % names.length]), btn -> {
                    int nv = (get.getAsInt() + 1) % names.length;
                    set.accept(nv);
                    btn.setMessage(Component.literal(label + ": " + names[nv]));
                }).bounds(x, y, w, 20).build();
                if (help != null) b.setTooltip(tip(help));
                return b;
            };
        }

        private static Maker sld(String label, double min, double max, int dec, DoubleSupplier get, DoubleConsumer set, String help) {
            return (x, y, w) -> new Slider(x, y, w, label, min, max, dec, get.getAsDouble(), set, help);
        }

        private List<Maker> items() {
            Cfg c = Cfg.I;
            List<Maker> l = new ArrayList<>();
            if (tab == 0) {
                l.add(tgl("Triggerbot", () -> c.trigEnabled, v -> c.trigEnabled = v,
                        "Master switch for the module."));
                l.add(bind(trigKey));
                l.add(cyc("Activation", new String[]{"Always", "Hold attack"}, () -> c.trigActivation, v -> c.trigActivation = v,
                        "Always: fires whenever a valid target is under your crosshair. Hold attack: only while you hold the attack key."));
                l.add(cyc("Weapon", WEAPON_NAMES, () -> c.trigWeapon, v -> c.trigWeapon = v,
                        "Restricts activation to the item currently in your main hand."));
                l.add(tgl("Players only", () -> c.trigPlayersOnly, v -> c.trigPlayersOnly = v,
                        "Ignore mobs and only trigger on other players."));
                l.add(tgl("Visible only", () -> c.trigVisible, v -> c.trigVisible = v,
                        "Require a clear line of sight to the target. Keep this ON for legit play."));
                l.add(tgl("Cooldown check", () -> c.trigCooldownCheck, v -> c.trigCooldownCheck = v,
                        "Waits for your weapon's attack cooldown to refill before swinging."));
                l.add(cyc("Crit/Sprint", new String[]{"Off", "Crit", "Sprint", "Smart"}, () -> c.trigCritMode, v -> c.trigCritMode = v,
                        "Off: ignores combat state. Crit: only hits while falling. Sprint: only while sprinting. Smart: hits on whichever is currently true, then gives up after the timeout below."));
                l.add(sld("Reach", 2.5, 3.5, 2, () -> c.trigReach, v -> c.trigReach = v,
                        "Max distance to the target's hitbox. Vanilla survival reach is 3.0."));
                l.add(sld("Min delay ms", 0, 300, 0, () -> c.trigMinDelay, v -> c.trigMinDelay = v,
                        "Lowest reaction delay after a target appears under your crosshair."));
                l.add(sld("Max delay ms", 0, 400, 0, () -> c.trigMaxDelay, v -> c.trigMaxDelay = v,
                        "Highest reaction delay. Randomized between min and max every time."));
                l.add(sld("Max CPS", 4, 20, 0, () -> c.trigMaxCps, v -> c.trigMaxCps = v,
                        "Hard cap on clicks per second, with natural variance under the cap."));
                l.add(sld("Hit chance %", 50, 100, 0, () -> c.trigHitChance, v -> c.trigHitChance = v,
                        "Chance each armed swing actually goes through."));
                l.add(sld("Hurt-time gate", 0, 10, 0, () -> c.trigHurtGate, v -> c.trigHurtGate = v,
                        "Only swings once the target's hit-invulnerability flash has mostly worn off. 10 disables this check."));
                l.add(sld("Cond timeout ms", 0, 600, 0, () -> c.trigCondTimeout, v -> c.trigCondTimeout = v,
                        "If Crit/Sprint mode isn't met, wait this long before swinging anyway. 0 means never waive it."));
                l.add(sld("Min cooldown", 0.8, 1.0, 2, () -> c.trigCdMin, v -> c.trigCdMin = v,
                        "Lower bound of the attack-strength threshold required to swing."));
                l.add(sld("Max cooldown", 0.8, 1.0, 2, () -> c.trigCdMax, v -> c.trigCdMax = v,
                        "Upper bound of that threshold, re-rolled after every hit."));
                l.add(tgl("Skip using item", () -> c.trigSkipUsing, v -> c.trigSkipUsing = v,
                        "Don't swing while blocking, eating, drawing a bow, etc."));
                l.add(tgl("Invisible targets", () -> c.trigInvisible, v -> c.trigInvisible = v,
                        "Allow targeting entities that are invisible to you."));
                l.add(tgl("Ignore teams", () -> c.trigTeams, v -> c.trigTeams = v,
                        "Allow targeting players on your own scoreboard team."));
                l.add(tgl("Ignore creative", () -> c.trigCreative, v -> c.trigCreative = v,
                        "Allow targeting players shown to be in creative mode."));
            } else {
                l.add(tgl("Aim Assist", () -> c.aimEnabled, v -> c.aimEnabled = v,
                        "Master switch for the module."));
                l.add(bind(aimKey));
                l.add(cyc("Activation", new String[]{"Always", "Hold attack"}, () -> c.aimActivation, v -> c.aimActivation = v,
                        "Always: assists whenever a valid target is in FOV. Hold attack: only while you hold the attack key."));
                l.add(cyc("Weapon", WEAPON_NAMES, () -> c.aimWeapon, v -> c.aimWeapon = v,
                        "Restricts assistance to the item currently in your main hand."));
                l.add(tgl("Players only", () -> c.aimPlayersOnly, v -> c.aimPlayersOnly = v,
                        "Ignore mobs and only assist toward other players."));
                l.add(tgl("Visible only", () -> c.aimVisible, v -> c.aimVisible = v,
                        "Only consider targets you have a clear line of sight to."));
                l.add(sld("Range", 3.0, 6.0, 1, () -> c.aimRange, v -> c.aimRange = v,
                        "Max distance at which a target is considered."));
                l.add(sld("FOV", 10, 180, 0, () -> c.aimFov, v -> c.aimFov = v,
                        "Cone, in degrees, around your crosshair that targets must fall inside to be considered."));
                l.add(cyc("Priority", new String[]{"Crosshair", "Distance", "Health"}, () -> c.aimPriority, v -> c.aimPriority = v,
                        "How the best target is chosen when more than one is in view."));
                l.add(sld("Smoothing", 0.05, 0.7, 2, () -> c.aimStrength, v -> c.aimStrength = v,
                        "Fraction of the remaining angle closed every tick. Higher snaps faster. Main speed/legitimacy trade-off."));
                l.add(sld("Max speed", 1, 40, 1, () -> c.aimMaxSpeed, v -> c.aimMaxSpeed = v,
                        "Hard cap, in degrees, on rotation per tick."));
                l.add(sld("Vertical", 0.0, 1.0, 2, () -> c.aimVertical, v -> c.aimVertical = v,
                        "Multiplier on vertical correction only."));
                l.add(sld("Jitter", 0.0, 1.0, 2, () -> c.aimJitter, v -> c.aimJitter = v,
                        "Small random wobble so the crosshair doesn't sit dead-center."));
                l.add(sld("Dropout %", 0, 30, 0, () -> c.aimDropout, v -> c.aimDropout = v,
                        "Chance each tick the assist does nothing."));
                l.add(sld("Edge margin", 0.0, 0.2, 2, () -> c.aimMargin, v -> c.aimMargin = v,
                        "Shrinks the hitbox inward before aiming at it."));
                l.add(cyc("Aim point", new String[]{"Nearest", "Body", "Head"}, () -> c.aimPoint, v -> c.aimPoint = v,
                        "Nearest: closest hitbox point to your look direction. Body/Head: a fixed point, easier to pattern-match."));
                l.add(tgl("Sticky target", () -> c.aimSticky, v -> c.aimSticky = v,
                        "Keeps correcting toward the same entity instead of flipping targets every tick."));
                l.add(sld("Engage delay ms", 0, 400, 0, () -> c.aimEngageDelay, v -> c.aimEngageDelay = v,
                        "Pause after acquiring a target before any correction starts."));
                l.add(sld("Ramp-up ticks", 0, 20, 0, () -> c.aimRamp, v -> c.aimRamp = v,
                        "Correction strength fades in over this many ticks after acquiring a target."));
                l.add(tgl("Stop on target", () -> c.aimStopOnTarget, v -> c.aimStopOnTarget = v,
                        "Stop correcting once your crosshair is already on the target."));
                l.add(tgl("Invisible targets", () -> c.aimInvisible, v -> c.aimInvisible = v,
                        "Allow targeting entities that are invisible to you."));
                l.add(tgl("Ignore teams", () -> c.aimTeams, v -> c.aimTeams = v,
                        "Allow targeting players on your own scoreboard team."));
                l.add(tgl("Ignore creative", () -> c.aimCreative, v -> c.aimCreative = v,
                        "Allow targeting players shown to be in creative mode."));
            }
            return l;
        }

        private void rebuild() {
            this.clearWidgets();
            int w = 150, gap = 6;
            int left = this.width / 2 - w - gap / 2;
            int right = this.width / 2 + gap / 2;
            int y0 = Math.max(4, this.height / 2 - 92);

            int base = this.width / 2 - 153;
            Button title = Button.builder(Component.literal("WiseClient"), b -> {}).bounds(base, y0, 90, 20).build();
            title.active = false;
            addRenderableWidget(title);
            addRenderableWidget(Button.builder(Component.literal(tab == 0 ? "[Triggerbot]" : "Triggerbot"),
                    b -> { tab = 0; page = 0; rebuild(); }).bounds(base + 96, y0, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal(tab == 1 ? "[Aim Assist]" : "Aim Assist"),
                    b -> { tab = 1; page = 0; rebuild(); }).bounds(base + 202, y0, 100, 20).build());

            addRenderableWidget(Button.builder(Component.literal("Preset: Legit"), b -> {
                if (tab == 0) Cfg.I.trigLegit(); else Cfg.I.aimLegit();
                rebuild();
            }).bounds(left, y0 + 24, w, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Preset: Blatant"), b -> {
                if (tab == 0) Cfg.I.trigBlatant(); else Cfg.I.aimBlatant();
                rebuild();
            }).bounds(right, y0 + 24, w, 20).build());

            List<Maker> items = items();
            int per = 8;
            int pages = Math.max(1, (items.size() + per - 1) / per);
            page = Mth.clamp(page, 0, pages - 1);
            for (int i = page * per; i < Math.min(items.size(), (page + 1) * per); i++) {
                int k = i - page * per;
                int x = (k % 2 == 0) ? left : right;
                int y = y0 + 48 + 24 * (k / 2);
                addRenderableWidget(items.get(i).make(x, y, w));
            }

            final int totalPages = pages;
            addRenderableWidget(Button.builder(Component.literal("Page " + (page + 1) + "/" + pages + "  >"),
                    b -> { page = (page + 1) % totalPages; rebuild(); }).bounds(left, y0 + 144, w, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Close (Right Shift)"), b -> this.onClose())
                    .bounds(right, y0 + 144, w, 20).build());
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (listening != null) {
                int code = event.key();
                boolean clear = code == GLFW.GLFW_KEY_ESCAPE || code == GLFW.GLFW_KEY_BACKSPACE || code == GLFW.GLFW_KEY_DELETE;
                listening.setKey(clear ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(code));
                KeyMapping.resetMapping();
                Minecraft.getInstance().options.save();
                listening = null;
                rebuild();
                return true;
            }
            if (openKey != null && openKey.matches(event)) {
                this.onClose();
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void removed() {
            Cfg.save();
        }
    }
}
