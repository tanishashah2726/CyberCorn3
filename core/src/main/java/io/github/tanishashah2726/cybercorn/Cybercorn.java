
package io.github.tanishashah2726.cybercorn;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;

/**
 * CYBERCORN - a 2D cyber-themed tower defense (single player + 2 player hot-seat).
 * Everything lives in this one file: game classes, UI, and procedurally synthesized sound.
 * Requires the "assets" folder (sprites/ and intro/) as the working directory.
 */
public class Cybercorn extends ApplicationAdapter {

    // =====================================================================
    //  CONSTANTS
    // =====================================================================
    static final int SW = 1280, SH = 720;              // virtual screen size
    static final float WW = 800, WH = 600;             // world (map) size
    static final float RANGE_SCALE = 2.2f;             // tower "range" units -> world pixels
    static final float SPEED_SCALE = 6f;               // enemy "speed" units -> world pixels / second
    static final int MAX_TOWER_LEVEL = 5, SP_WAVES = 15, MP_WAVES = 10;
    static final int CELL = 40, COLS = 20, ROWS = 13;  // multiplayer placement grid
    static final String COL_LETTERS = "ABCDEFGHIJKLMNOPQRST";
    static final float BARN_X = 745, BARN_Y = 295;

    // Palette from the design document (+ light tints of them for text/highlights)
    static final Color SLATE = Color.valueOf("2D3E44"), NAVY = Color.valueOf("1A2552"), OLIVE = Color.valueOf("577011"),
            AMBER = Color.valueOf("B87700"), RED = Color.valueOf("A61523");
    static final Color CREAM = Color.valueOf("F3E9C6"), GOLD = Color.valueOf("FFD34D"), DARK = Color.valueOf("0B1020");
    static final Color OLIVE_HI = OLIVE.cpy().lerp(Color.WHITE, 0.35f), RED_HI = RED.cpy().lerp(Color.WHITE, 0.3f);
    static final Color PANEL = NAVY.cpy().lerp(Color.BLACK, 0.3f), GROUND = OLIVE.cpy().lerp(Color.BLACK, 0.55f);
    static final Color DIRT = AMBER.cpy().lerp(SLATE, 0.3f), DIRT_EDGE = AMBER.cpy().lerp(Color.BLACK, 0.6f);

    enum Screen { MENU, HELP, INTRO, SP, MP }

    // ---------- Tower / enemy / booster data (straight from the game document) ----------
    enum TowerType {
        //        label        description                 range interval dmg cost rangeUp dmgUp upgradeCost
        SCARECROW("Scarecrow", "Summons crows to attack", 50, 0.7f, 10, 30, 5, 5, 40),
        MICROWAVE("Microwave", "Shoots balls of fire", 40, 1.0f, 15, 40, 3, 3, 45),
        FARMER("Farmer", "Shoots pitchforks", 70, 0.3f, 5, 60, 3, 5, 50);
        final String label, desc; final int range, damage, cost, rangeUp, damageUp, upgradeCost; final float interval;
        TowerType(String l, String d, int r, float iv, int dm, int c, int ru, int du, int uc) {
            label = l; desc = d; range = r; interval = iv; damage = dm; cost = c; rangeUp = ru; damageUp = du; upgradeCost = uc;
        }
    }

    enum EnemyType {
        EASY("Easy Corn", "Mostly corn, 20% robot", 40, 5, 15, 30, 10, 10, 3, 40),
        MEDIUM("Medium Corn", "Mostly corn, 50% robot", 75, 10, 10, 40, 25, 15, 3, 45),
        HARD("Hard Corn", "Mostly corn, 80% robot", 150, 15, 5, 60, 45, 30, 3, 50);
        final String label, desc; final int health, barnDamage, speed, cost, hpUp, dmgUp, spdUp, upgradeCost;
        EnemyType(String l, String d, int h, int bd, int s, int c, int hu, int du, int su, int uc) {
            label = l; desc = d; health = h; barnDamage = bd; speed = s; cost = c; hpUp = hu; dmgUp = du; spdUp = su; upgradeCost = uc;
        }
    }

    static final String[] P1_BOOST = {"Sabotage", "Slow Down", "Fire Up", "Hacked", "Security"};
    static final String[] P2_BOOST = {"Sabotage", "Speed Boost", "Teleportation", "Hacked", "Security"};
    static final int[] BOOST_COST = {50, 50, 60, 40, 20};
    static final String[] P1_BOOST_DESC = {
            "Two random enemies go slower and do less barn damage. Lasts one wave.",
            "Cuts the speed of every enemy in half. Lasts one wave.",
            "Your towers shoot at twice their normal speed. Lasts one wave.",
            "Forces Player 2 into a button-mashing minigame during buy time. One use.",
            "If you get hacked, the hack bounces to the other player. One use."};
    static final String[] P2_BOOST_DESC = {
            "One random tower shoots slower and does less damage. Lasts one wave.",
            "Doubles the speed of every enemy. Lasts one wave.",
            "Enemies spawn at the half-way point of the path. Lasts one wave.",
            "Forces Player 1 into a button-mashing minigame during buy time. One use.",
            "If you get hacked, the hack bounces to the other player. One use."};

    // =====================================================================
    //  SMALL DATA CLASSES (objects with constructors + instance methods)
    // =====================================================================

    /** Sprite-sheet animation cut into a grid of equally sized frames (row-major order). */
    static class Anim {
        final Texture tex; final TextureRegion[] frames; final float fps;
        Anim(String file, int fw, int fh, int maxFrames, float fps) {
            tex = new Texture(Gdx.files.internal(file));
            tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            int cols = tex.getWidth() / fw, rows = tex.getHeight() / fh;
            int n = Math.min(maxFrames, cols * rows);
            frames = new TextureRegion[n];
            for (int i = 0; i < n; i++) frames[i] = new TextureRegion(tex, (i % cols) * fw, (i / cols) * fh, fw, fh);
            this.fps = fps;
        }
        TextureRegion loop(float t) { return frames[((int) (t * fps)) % frames.length]; }
        TextureRegion progress(float p) { return frames[Math.min(frames.length - 1, (int) (MathUtils.clamp(p, 0, 1) * frames.length))]; }
    }

    /** The winding corn-maze path made of straight segments. */
    static class Path {
        final float[] x, y, segLen; final float total;
        Path(float[] x, float[] y) {
            this.x = x; this.y = y; segLen = new float[x.length - 1];
            float sum = 0;
            for (int i = 0; i < segLen.length; i++) { segLen[i] = (float) Math.hypot(x[i + 1] - x[i], y[i + 1] - y[i]); sum += segLen[i]; }
            total = sum;
        }
        /** Walks along the path (while loop) and returns the point at distance d. */
        Vector2 pointAt(float d, Vector2 out) {
            d = MathUtils.clamp(d, 0, total);
            int i = 0;
            while (i < segLen.length - 1 && d > segLen[i]) { d -= segLen[i]; i++; }
            float t = segLen[i] == 0 ? 0 : d / segLen[i];
            return out.set(x[i] + (x[i + 1] - x[i]) * t, y[i] + (y[i + 1] - y[i]) * t);
        }
        /** Smallest distance from a point to any path segment (min tracker). */
        float distanceTo(float px, float py) {
            float best = Float.MAX_VALUE;
            for (int i = 0; i < segLen.length; i++)
                best = Math.min(best, Intersector.distanceSegmentPoint(x[i], y[i], x[i + 1], y[i + 1], px, py));
            return best;
        }
    }

    static class Enemy {
        final EnemyType type; final int level; final float maxHp; float hp, dist, speedMul = 1, dmgMul = 1;
        final int barnDamage; boolean dead, reached; int hits; float surviveTimer, flash, animT, x, y;
        Enemy(EnemyType t, int level, float startDist) {
            type = t; this.level = level; maxHp = t.health + t.hpUp * level; hp = maxHp;
            barnDamage = t.barnDamage + t.dmgUp * level; dist = startDist; animT = MathUtils.random(2f);
        }
        float baseSpeed() { return (type.speed + type.spdUp * level) * SPEED_SCALE; }
    }

    static class Tower {
        final TowerType type; int level, spent; final float x, y; float cooldown, shootT, shootDur = 0.25f, animT;
        boolean confirmed = true, sabotaged; Enemy target;
        Tower(TowerType t, float x, float y) { type = t; this.x = x; this.y = y; spent = t.cost; }
        float range() { return (type.range + type.rangeUp * level) * RANGE_SCALE; }
        int rangeUnits() { return type.range + type.rangeUp * level; }
        int damage() { return type.damage + type.damageUp * level; }
        boolean maxed() { return level >= MAX_TOWER_LEVEL; }
        int sellValue() { return (int) (spent * 0.6f); }
    }

    static class Shot {
        final TowerType kind; float x, y, dmg, t; final Enemy target; boolean done;
        Shot(TowerType k, float x, float y, Enemy target, float dmg) { kind = k; this.x = x; this.y = y; this.target = target; this.dmg = dmg; }
    }

    static class Particle {
        float x, y, vx, vy, life, max, size; final Color col;
        Particle(float x, float y, float vx, float vy, float life, float size, Color c) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.life = max = life; this.size = size; col = c;
        }
    }

    /** One thing a multiplayer player bought but has not yet locked in with READY. */
    static class Purchase {
        final String label; final int cost; final Runnable undo;
        Purchase(String label, int cost, Runnable undo) { this.label = label; this.cost = cost; this.undo = undo; }
    }

    static class Player {
        int money = 50, tab, security, points; boolean ready, hacked; float hackBar, toastT; String toast = "";
        final int[] sel = new int[2];
        final boolean[] boughtBoost = new boolean[5];
        final ArrayList<Purchase> pending = new ArrayList<Purchase>();
    }

    // =====================================================================
    //  FIELDS
    // =====================================================================
    SpriteBatch batch; OrthographicCamera cam; Viewport vp; BitmapFont font; final GlyphLayout gl = new GlyphLayout();
    Texture pxTex, circleTex, ringTex, barnTex; TextureRegion pxR;
    Anim aEasy, aMed, aHard, aCrow, aFire, aFork; final Anim[][] towerAnims = new Anim[3][3];
    Texture[] introFrames; float introT;

    // input state (refreshed every frame)
    float mx, my, time, fade = 1; boolean clicked, rightClicked; final Vector2 tmpV = new Vector2(), tmpP = new Vector2();
    float helpScroll; int helpTab; int hoverNow, hoverPrev; boolean muted;

    Screen screen = Screen.MENU;
    float mapS = 1.6f, mapOX, mapOY = -150;            // world -> screen transform

    // shared simulation state
    Path path; ArrayList<Enemy> enemies = new ArrayList<Enemy>(); ArrayList<Tower> towers = new ArrayList<Tower>();
    ArrayList<Shot> shots = new ArrayList<Shot>(); ArrayList<Particle> parts = new ArrayList<Particle>();
    ArrayList<Enemy> spawnQueue = new ArrayList<Enemy>(); ArrayList<Enemy> menuEnemies = new ArrayList<Enemy>();
    float spawnTimer, spawnGap = 0.8f, barnHealth = 100, barnShake, menuSpawn;
    float enemySpeedMul = 1, towerSpeedMul = 1, towerDmgMul = 1;
    boolean waveActive, waveEnded; int killsThisWave, reachedThisWave, p1Points, p2Points;
    float[] stalkX, stalkY, stalkShade;
    boolean gameOver; String endTitle = "", endSub = ""; ArrayList<String> endLines = new ArrayList<String>();

    // single player state
    int money, wave = 1, secLevel; boolean panelOpen = true, fast, hacked, popupOpen; float panelAnim = 1, popupAnim, hackTimer, hackBar;
    TowerType placingType; Tower selected; String toastText = ""; float toastT;

    // multiplayer state
    final Player p1 = new Player(), p2 = new Player();
    int mpWave = 1, mpPhase;                           // phases: 0 buy, 1 wave, 2 intermission
    float buyTimer = 120, interTimer, mpPanel = 1;
    final ArrayList<Integer> roster = new ArrayList<Integer>(); final int[] enemyLevel = new int[3];
    final boolean[] b1Active = new boolean[5], b2Active = new boolean[5];
    boolean p1Placing; TowerType p1PlaceType; int curCol = 9, curRow = 6;

    // audio
    static final int SR = 22050;
    final HashMap<String, Sound> sfx = new HashMap<String, Sound>(); final HashMap<String, Float> lastPlayed = new HashMap<String, Float>();
    Music music;

    // =====================================================================
    //  LIFECYCLE
    // =====================================================================
    @Override public void create() {
        batch = new SpriteBatch(); cam = new OrthographicCamera(); vp = new FitViewport(SW, SH, cam);
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888); pm.setColor(Color.WHITE); pm.fill();
        pxTex = new Texture(pm); pm.dispose(); pxR = new TextureRegion(pxTex);
        circleTex = makeCircle(false); ringTex = makeCircle(true);
        font = new BitmapFont(); font.getRegion().getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        loadArt(); buildPath(); buildStalks(); initAudio();
        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override public boolean scrolled(float ax, float ay) { helpScroll += ay * 45; return true; }
        });
        music.play();
    }

    @Override public void resize(int w, int h) { vp.update(w, h, true); }

    @Override public void dispose() { batch.dispose(); font.dispose(); }

    /** Loads every sprite sheet. Sheets are grids of frames; counts come from the Piskel files. */
    void loadArt() {
        aEasy = new Anim("sprites/easy.png", 32, 32, 4, 8); aMed = new Anim("sprites/medium.png", 32, 32, 4, 8); aHard = new Anim("sprites/hard.png", 32, 32, 4, 8);
        towerAnims[0][0] = new Anim("sprites/scarecrow_idle.png", 48, 48, 2, 3); towerAnims[0][1] = new Anim("sprites/scarecrow_charging.png", 48, 48, 9, 9);
        towerAnims[0][2] = new Anim("sprites/scarecrow_shooting.png", 48, 48, 5, 9);
        towerAnims[1][0] = new Anim("sprites/microwave_idle.png", 48, 48, 4, 3); towerAnims[1][1] = new Anim("sprites/microwave_charging.png", 48, 48, 6, 8);
        towerAnims[1][2] = new Anim("sprites/microwave_shooting.png", 48, 48, 9, 8);
        towerAnims[2][0] = new Anim("sprites/farmer_idle.png", 48, 48, 2, 3); towerAnims[2][1] = new Anim("sprites/farmer_charging.png", 48, 48, 3, 6);
        towerAnims[2][2] = new Anim("sprites/farmer_shooting.png", 48, 48, 2, 6);
        aCrow = new Anim("sprites/crow.png", 12, 12, 2, 9); aFire = new Anim("sprites/fireball.png", 12, 12, 1, 1); aFork = new Anim("sprites/pitchfork.png", 12, 12, 1, 1);
        barnTex = new Texture(Gdx.files.internal("sprites/barn.png")); barnTex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
    }

    Anim enemyAnim(EnemyType t) { return t == EnemyType.EASY ? aEasy : t == EnemyType.MEDIUM ? aMed : aHard; }

    /** Soft-edged filled circle (or thin ring) texture generated in code. */
    Texture makeCircle(boolean ring) {
        int n = 256; float r = n / 2f; Pixmap pm = new Pixmap(n, n, Pixmap.Format.RGBA8888);
        for (int yy = 0; yy < n; yy++) for (int xx = 0; xx < n; xx++) {
            float d = (float) Math.hypot(xx + 0.5f - r, yy + 0.5f - r);
            float a = ring ? MathUtils.clamp(2.5f - Math.abs(d - (r - 3)), 0, 1) : MathUtils.clamp(r - d, 0, 1);
            pm.drawPixel(xx, yy, Color.rgba8888(1, 1, 1, a));
        }
        Texture t = new Texture(pm); pm.dispose(); t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); return t;
    }

    /** The serpentine path: starts off-screen left, ends at the barn on the right. */
    void buildPath() {
        path = new Path(new float[]{-40, 110, 110, 270, 270, 430, 430, 590, 590, 690},
                        new float[]{110, 110, 470, 470, 170, 170, 470, 470, 270, 270});
    }

    /** Pre-computes the corn stalks that make up the maze walls (skipping the path corridor). */
    void buildStalks() {
        java.util.Random rnd = new java.util.Random(7); ArrayList<float[]> list = new ArrayList<float[]>();
        // Continue the corn-maze scenery beyond the playable map edges. These
        // extra rows/columns are revealed when the side panels slide away.
        for (float yy = -110; yy < WH + 170; yy += 11)
            for (float xx = -170; xx < WW + 300; xx += 13) {
                float px = xx + rnd.nextFloat() * 7, py = yy + rnd.nextFloat() * 6;
                if (path.distanceTo(px, py) > 34 && Math.hypot(px - BARN_X, py - BARN_Y) > 58) list.add(new float[]{px, py, rnd.nextFloat()});
            }
        stalkX = new float[list.size()]; stalkY = new float[list.size()]; stalkShade = new float[list.size()];
        for (int i = 0; i < list.size(); i++) { stalkX[i] = list.get(i)[0]; stalkY[i] = list.get(i)[1]; stalkShade[i] = list.get(i)[2]; }
    }

    // =====================================================================
    //  AUDIO - every sound effect and the music loop are synthesized here in Java
    // =====================================================================
    void initAudio() {
        FileHandle dir = Gdx.files.absolute(System.getProperty("java.io.tmpdir") + "/cybercorn_audio"); dir.mkdirs();
        float[] b;
        b = buf(0.07f); note(b, 0, 0.07f, 900, 1300, 1, 0.5f, 25); addSfx(dir, "click", b);
        b = buf(0.04f); note(b, 0, 0.04f, 700, 800, 4, 0.4f, 40); addSfx(dir, "hover", b);
        b = buf(0.25f); note(b, 0, 0.22f, 220, 70, 0, 0.9f, 12); note(b, 0, 0.05f, 0, 0, 3, 0.3f, 50); addSfx(dir, "place", b);
        b = buf(0.3f); note(b, 0, 0.09f, 988, 988, 1, 0.35f, 10); note(b, 0.08f, 0.2f, 1319, 1319, 1, 0.35f, 9); addSfx(dir, "buy", b);
        b = buf(0.3f); note(b, 0, 0.25f, 170, 110, 2, 0.5f, 6); addSfx(dir, "error", b);
        b = buf(0.18f); note(b, 0, 0.16f, 750, 380, 2, 0.35f, 14); note(b, 0.03f, 0.1f, 1100, 600, 4, 0.3f, 18); addSfx(dir, "crow", b);
        b = buf(0.3f); note(b, 0, 0.28f, 0, 0, 3, 0.45f, 11); note(b, 0, 0.25f, 320, 120, 0, 0.5f, 10); addSfx(dir, "fire", b);
        b = buf(0.1f); note(b, 0, 0.09f, 1500, 500, 4, 0.5f, 22); addSfx(dir, "fork", b);
        b = buf(0.05f); note(b, 0, 0.05f, 0, 0, 3, 0.35f, 60); addSfx(dir, "hit", b);
        b = buf(0.22f); note(b, 0, 0.14f, 400, 1300, 1, 0.3f, 14); note(b, 0.05f, 0.16f, 800, 1800, 4, 0.3f, 14); addSfx(dir, "pop", b);
        b = buf(0.5f); note(b, 0, 0.45f, 130, 40, 0, 1f, 7); note(b, 0, 0.2f, 0, 0, 3, 0.5f, 14); addSfx(dir, "barn", b);
        b = buf(0.8f); note(b, 0, 0.25f, 262, 262, 2, 0.35f, 4); note(b, 0.2f, 0.25f, 330, 330, 2, 0.35f, 4); note(b, 0.4f, 0.4f, 392, 392, 2, 0.4f, 3); addSfx(dir, "wave", b);
        b = buf(1.4f); float[] win = {523, 659, 784, 1047, 784, 1047};
        for (int i = 0; i < win.length; i++) note(b, i * 0.17f, 0.3f, win[i], win[i], 1, 0.3f, 5); addSfx(dir, "win", b);
        b = buf(1.8f); float[] lose = {392, 330, 262, 196, 131};
        for (int i = 0; i < lose.length; i++) note(b, i * 0.3f, 0.4f, lose[i], lose[i] * 0.97f, 2, 0.35f, 3.5f); addSfx(dir, "lose", b);
        b = buf(0.8f);
        for (int i = 0; i < 4; i++) note(b, i * 0.2f, 0.18f, i % 2 == 0 ? 880 : 620, i % 2 == 0 ? 880 : 620, 1, 0.35f, 6); addSfx(dir, "hack", b);
        b = buf(0.5f); float[] ok = {523, 659, 784, 1047};
        for (int i = 0; i < ok.length; i++) note(b, i * 0.08f, 0.2f, ok[i], ok[i], 1, 0.3f, 8); addSfx(dir, "hackdone", b);
        b = buf(0.35f); note(b, 0, 0.3f, 523, 1046, 1, 0.35f, 7); note(b, 0.1f, 0.25f, 784, 1568, 4, 0.3f, 8); addSfx(dir, "upgrade", b);
        b = buf(0.25f); note(b, 0, 0.22f, 1000, 300, 1, 0.35f, 10); addSfx(dir, "sell", b);
        music = makeMusic(dir); music.setLooping(true); music.setVolume(0.32f);
    }

    float[] buf(float sec) { return new float[(int) (sec * SR)]; }

    /** Adds one synthesized note into a buffer. wave: 0 sine, 1 square, 2 saw, 3 noise, 4 triangle. */
    void note(float[] b, float start, float dur, float f0, float f1, int wave, float vol, float decay) {
        int s = (int) (start * SR), n = (int) (dur * SR); double phase = 0;
        for (int i = 0; i < n && s + i < b.length; i++) {
            float t = (float) i / n, f = f0 + (f1 - f0) * t; phase += f / SR;
            float ph = (float) (phase - Math.floor(phase)), v;
            switch (wave) {
                case 0: v = (float) Math.sin(ph * 2 * Math.PI); break;
                case 1: v = ph < 0.5f ? 1 : -1; break;
                case 2: v = 2 * ph - 1; break;
                case 3: v = MathUtils.random(-1f, 1f); break;
                default: v = Math.abs(4 * ph - 2) - 1;
            }
            float env = Math.min(1f, i / (0.004f * SR)) * Math.min(1f, (n - i) / (0.006f * SR)) * (float) Math.exp(-decay * i / (float) SR);
            b[s + i] += v * vol * env;
        }
    }

    byte[] toWav(float[] b) {
        float peak = 0.01f; for (float v : b) peak = Math.max(peak, Math.abs(v));
        float gain = Math.min(1f, 0.9f / peak);
        ByteBuffer bb = ByteBuffer.allocate(44 + b.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + b.length * 2).put("WAVE".getBytes()).put("fmt ".getBytes());
        bb.putInt(16).putShort((short) 1).putShort((short) 1).putInt(SR).putInt(SR * 2).putShort((short) 2).putShort((short) 16);
        bb.put("data".getBytes()).putInt(b.length * 2);
        for (float v : b) bb.putShort((short) (MathUtils.clamp(v * gain, -1f, 1f) * 32000));
        return bb.array();
    }

    void addSfx(FileHandle dir, String name, float[] b) {
        FileHandle f = dir.child(name + ".wav"); f.writeBytes(toWav(b), false); sfx.put(name, Gdx.audio.newSound(f));
    }

    float hz(int semitonesFromA4) { return (float) (440 * Math.pow(2, semitonesFromA4 / 12.0)); }

    /** A moody 8-bar chiptune loop (Am - F - C - G) with arpeggios, bass and hi-hats. */
    Music makeMusic(FileHandle dir) {
        float beat = 0.625f, bar = beat * 4; float[] b = buf(bar * 8);
        int[] roots = {-24, -28, -21, -26};
        int[][] tones = {{0, 3, 7}, {-4, 0, 3}, {3, 7, 10}, {-2, 2, 5}};
        int[] pattern = {0, 1, 2, 1, 0, 1, 2, 1};
        for (int k = 0; k < 8; k++) {
            int chord = k % 4; float t0 = k * bar;
            for (int i = 0; i < 8; i++) {
                note(b, t0 + i * beat / 2, 0.26f, hz(tones[chord][pattern[i]]), hz(tones[chord][pattern[i]]), 1, 0.05f, 7);
                note(b, t0 + i * beat / 2 + beat / 4, 0.04f, 0, 0, 3, 0.025f, 60);
            }
            note(b, t0, 0.6f, hz(roots[chord]), hz(roots[chord]), 4, 0.3f, 2.2f);
            note(b, t0 + 2 * beat, 0.6f, hz(roots[chord]), hz(roots[chord]), 4, 0.3f, 2.2f);
            note(b, t0, 0.12f, 120, 40, 0, 0.3f, 18); note(b, t0 + 2 * beat, 0.12f, 120, 40, 0, 0.3f, 18);
            if (k >= 4) note(b, t0 + beat * 3, 0.5f, hz(tones[chord][2] + 12), hz(tones[chord][2] + 12), 0, 0.06f, 3);
        }
        FileHandle f = dir.child("music.wav"); f.writeBytes(toWav(b), false);
        return Gdx.audio.newMusic(f);
    }

    void play(String name) { play(name, 0.8f, 1f); }
    void play(String name, float vol, float pitch) {
        if (muted) return;
        Float last = lastPlayed.get(name);
        if (last != null && time - last < 0.05f) return;      // avoid stacking the same sound
        lastPlayed.put(name, time);
        Sound s = sfx.get(name);
        if (s != null) s.play(vol, pitch, 0);
    }

    // =====================================================================
    //  DRAW HELPERS
    // =====================================================================
    final Color tc = new Color(), tc2 = new Color();

    float sx(float wx) { return mapOX + wx * mapS; }
    float sy(float wy) { return mapOY + wy * mapS; }
    void setMap(float s, float ox, float oy) { mapS = s; mapOX = ox; mapOY = oy; }
    float approach(float a, float b, float d) { return a < b ? Math.min(a + d, b) : Math.max(a - d, b); }
    String fmtTime(float s) { int t = Math.max(0, (int) Math.ceil(s)); return (t / 60) + ":" + (t % 60 < 10 ? "0" : "") + (t % 60); }
    boolean inside(float x, float y, float w, float h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }
    boolean just(int key) { return Gdx.input.isKeyJustPressed(key); }

    void px(float x, float y, float w, float h, Color c, float a) { batch.setColor(c.r, c.g, c.b, c.a * a); batch.draw(pxTex, x, y, w, h); }
    void circle(float cx, float cy, float r, Color c, float a) { batch.setColor(c.r, c.g, c.b, c.a * a); batch.draw(circleTex, cx - r, cy - r, r * 2, r * 2); }
    void ring(float cx, float cy, float r, Color c, float a) { batch.setColor(c.r, c.g, c.b, c.a * a); batch.draw(ringTex, cx - r, cy - r, r * 2, r * 2); }
    void sprite(TextureRegion r, float cx, float cy, float w, float h, float a) { batch.setColor(1, 1, 1, a); batch.draw(r, cx - w / 2, cy - h / 2, w, h); }

    /** Bordered panel with a subtle top sheen. */
    void panel(float x, float y, float w, float h, Color fill, Color border, float a) {
        px(x - 2, y - 2, w + 4, h + 4, border, a); px(x, y, w, h, fill, a); px(x, y + h * 0.55f, w, h * 0.45f, Color.WHITE, 0.035f * a);
    }

    void text(String s, float x, float yTop, float sc, Color c) {
        font.getData().setScale(sc); font.setColor(0, 0, 0, 0.6f * c.a); font.draw(batch, s, x + 1.5f, yTop - 1.5f); font.setColor(c); font.draw(batch, s, x, yTop);
    }
    float textW(String s, float sc) { font.getData().setScale(sc); gl.setText(font, s); return gl.width; }
    void textC(String s, float cx, float yTop, float sc, Color c) { text(s, cx - textW(s, sc) / 2, yTop, sc, c); }
    void textR(String s, float rx, float yTop, float sc, Color c) { text(s, rx - textW(s, sc), yTop, sc, c); }
    /** Draws wrapped text and returns its height. */
    float wrap(String s, float x, float yTop, float w, float sc, Color c) {
        font.getData().setScale(sc);
        gl.setText(font, s, tc2.set(0, 0, 0, 0.55f * c.a), w, Align.left, true); font.draw(batch, gl, x + 1.2f, yTop - 1.2f);
        gl.setText(font, s, c, w, Align.left, true); font.draw(batch, gl, x, yTop);
        return gl.height;
    }
    float wrapH(String s, float w, float sc) { font.getData().setScale(sc); gl.setText(font, s, Color.WHITE, w, Align.left, true); return gl.height; }

    /** Immediate-mode button: draws itself and returns true on the frame it is clicked. */
    boolean button(String label, float x, float y, float w, float h, Color base, boolean enabled, float sc) {
        boolean hover = enabled && inside(x, y, w, h); int id = (int) (x * 7 + y * 13 + w);
        if (hover) { if (hoverPrev != id) play("hover", 0.3f, 1f); hoverNow = id; }
        px(x - 2, y - 2, w + 4, h + 4, hover ? GOLD : DARK, enabled ? 1f : 0.5f);
        px(x, y, w, h, enabled ? base : SLATE, hover ? 1f : 0.9f);
        px(x, y + h * 0.5f, w, h * 0.5f, Color.WHITE, hover ? 0.12f : 0.05f); px(x, y, w, 3, Color.BLACK, 0.3f);
        textC(label, x + w / 2, y + h / 2 + 7.5f * sc, sc, enabled ? CREAM : tc.set(CREAM.r, CREAM.g, CREAM.b, 0.45f));
        if (hover && clicked) { clicked = false; play("click"); return true; }
        return false;
    }

    void bar(float x, float y, float w, float h, float frac) {
        frac = MathUtils.clamp(frac, 0, 1);
        px(x - 1.5f, y - 1.5f, w + 3, h + 3, DARK, 0.9f); px(x, y, w, h, SLATE, 1);
        px(x, y, w * frac, h, frac > 0.5f ? OLIVE_HI : frac > 0.25f ? AMBER : RED_HI, 1); px(x, y + h * 0.5f, w * frac, h * 0.5f, Color.WHITE, 0.15f);
    }

    // =====================================================================
    //  WORLD DRAWING (map transform: sx/sy/mapS)
    // =====================================================================
    void seg(int i, float w, Color c) {
        float x0 = sx(path.x[i]), y0 = sy(path.y[i]), x1 = sx(path.x[i + 1]), y1 = sy(path.y[i + 1]);
        float len = (float) Math.hypot(x1 - x0, y1 - y0), ang = MathUtils.atan2(y1 - y0, x1 - x0) * MathUtils.radiansToDegrees;
        batch.setColor(c); batch.draw(pxR, x0, y0 - w * mapS / 2, 0, w * mapS / 2, len, w * mapS, 1, 1, ang);
    }

    /** Night corn maze: ground, swaying stalk walls, dirt path with centre dashes. */
    void drawField() {
        // The field fills the viewport; the maze details continue past the
        // playable map so sliding panels never uncover a black strip.
        px(0, 0, SW, SH, GROUND, 1);
        px(sx(0), sy(0), WW * mapS, WH * mapS, GROUND, 1);
        float pw = 46;
        for (int i = 0; i < path.segLen.length; i++) seg(i, pw + 10, DIRT_EDGE);
        for (int i = 0; i <= path.segLen.length; i++) circle(sx(path.x[i]), sy(path.y[i]), (pw + 10) / 2 * mapS, DIRT_EDGE, 1);
        for (int i = 0; i < path.segLen.length; i++) seg(i, pw, DIRT);
        for (int i = 0; i <= path.segLen.length; i++) circle(sx(path.x[i]), sy(path.y[i]), pw / 2 * mapS, DIRT, 1);
        for (float d = 10; d < path.total; d += 26) { path.pointAt(d, tmpP); circle(sx(tmpP.x), sy(tmpP.y), 2f * mapS, AMBER.cpy().lerp(Color.WHITE, 0.25f), 0.45f); }
        for (int i = 0; i < stalkX.length; i++) {
            float x = sx(stalkX[i]), y = sy(stalkY[i]);
            if (x < -20 || x > SW + 20 || y < -20 || y > SH + 20) continue;
            float sway = (float) Math.sin(time * 1.4f + stalkX[i] * 0.05f + stalkY[i] * 0.03f) * 1.5f * mapS, m = mapS;
            tc.set(OLIVE).lerp(SLATE, stalkShade[i] * 0.55f);
            px(x - m, y, 2 * m, 10 * m, tc, 1);
            tc.lerp(Color.WHITE, 0.2f);
            px(x - 5 * m + sway * 0.3f, y + 4 * m, 5 * m, 2 * m, tc, 1); px(x + sway * 0.3f, y + 6.5f * m, 5 * m, 2 * m, tc, 1);
            tc.set(AMBER).lerp(SLATE, stalkShade[i] * 0.3f);
            px(x - m + sway, y + 10 * m, 2 * m, 4 * m, tc, 1);
        }
    }

    void drawBarn() {
        float shake = barnShake > 0 ? MathUtils.sin(time * 70) * 4 * barnShake : 0, cx = sx(BARN_X), cy = sy(BARN_Y);
        batch.setColor(0, 0, 0, 0.4f); batch.draw(circleTex, cx - 56 * mapS, cy - 56 * mapS, 112 * mapS, 30 * mapS);
        if (barnShake > 0) batch.setColor(1, 0.55f, 0.55f, 1); else batch.setColor(Color.WHITE);
        batch.draw(barnTex, cx - 52 * mapS + shake, cy - 48 * mapS, 104 * mapS, 104 * mapS);
        bar(cx - 46 * mapS, cy - 66 * mapS, 92 * mapS, 9 * mapS, barnHealth / 100f);
        textC("BARN  " + (int) Math.ceil(barnHealth), cx, cy - 74 * mapS, 0.8f * mapS, CREAM);
    }

    float effInterval(Tower t) { return t.type.interval / towerSpeedMul * (t.sabotaged ? 2f : 1f); }

    TextureRegion towerFrame(Tower t) {
        Anim[] a = towerAnims[t.type.ordinal()];
        if (t.shootT > 0) return a[2].progress(1 - t.shootT / t.shootDur);
        if (t.target != null) return a[1].progress(1 - t.cooldown / effInterval(t));
        return a[0].loop(t.animT);
    }

    void drawTower(Tower t) {
        float cx = sx(t.x), cy = sy(t.y), m = mapS;
        batch.setColor(0, 0, 0, 0.35f); batch.draw(circleTex, cx - 20 * m, cy - 14 * m, 40 * m, 15 * m);
        batch.setColor(1, 1, t.sabotaged ? 0.5f : 1, t.confirmed ? 1f : 0.65f);
        batch.draw(towerFrame(t), cx - 27 * m, cy - 12 * m, 54 * m, 54 * m);
        for (int i = 0; i < t.level; i++) px(cx - 14 * m + i * 6 * m, cy - 19 * m, 4 * m, 4 * m, GOLD, 1);
    }

    void drawEnemy(Enemy e) {
        float cx = sx(e.x), cy = sy(e.y), m = mapS, size = (e.type == EnemyType.HARD ? 46 : e.type == EnemyType.MEDIUM ? 42 : 38) * m;
        batch.setColor(0, 0, 0, 0.35f); batch.draw(circleTex, cx - size * 0.4f, cy - 8 * m, size * 0.8f, 11 * m);
        if (e.flash > 0) batch.setColor(1, 0.45f, 0.45f, 1);
        else if (e.speedMul < 1f) batch.setColor(0.65f, 0.75f, 1f, 1);
        else batch.setColor(Color.WHITE);
        batch.draw(enemyAnim(e.type).loop(e.animT), cx - size / 2, cy - 6 * m, size, size);
        if (e.hp < e.maxHp) bar(cx - 16 * m, cy + size - 2 * m, 32 * m, 4 * m, e.hp / e.maxHp);
    }

    void drawShots() {
        float m = mapS;
        for (Shot s : shots) {
            float cx = sx(s.x), cy = sy(s.y), w = 22 * m;
            if (s.kind == TowerType.SCARECROW) {
                boolean left = s.target.x < s.x; TextureRegion r = aCrow.loop(s.t); batch.setColor(Color.WHITE);
                batch.draw(r, cx + (left ? w / 2 : -w / 2), cy - w / 2, left ? -w : w, w);
            } else if (s.kind == TowerType.MICROWAVE) {
                circle(cx, cy, 14 * m, GOLD, 0.25f); batch.setColor(Color.WHITE);
                batch.draw(aFire.frames[0], cx - w / 2, cy - w / 2, w / 2, w / 2, w, w, 1, 1, s.t * 400);
            } else {
                float ang = MathUtils.atan2(s.target.y - s.y, s.target.x - s.x) * MathUtils.radiansToDegrees; batch.setColor(Color.WHITE);
                batch.draw(aFork.frames[0], cx - w / 2, cy - w / 2, w / 2, w / 2, w, w, 1, 1, ang);
            }
        }
        for (Particle p : parts) circle(sx(p.x), sy(p.y), p.size * mapS * (p.life / p.max), p.col, Math.min(1f, p.life / p.max * 1.5f));
    }

    void drawEntities() {
        for (Tower t : towers) drawTower(t);
        for (Enemy e : enemies) drawEnemy(e);
        drawShots();
    }

    /** Security camera look: scanlines, vignette, corner brackets. */
    void drawCamOverlay() {
        for (float y = 0; y < SH; y += 4) px(0, y, SW, 1.4f, Color.BLACK, 0.1f);
        for (int i = 0; i < 12; i++) {
            float a = 0.022f * (12 - i);
            px(0, i * 8, SW, 8, Color.BLACK, a); px(0, SH - (i + 1) * 8, SW, 8, Color.BLACK, a);
            px(i * 10, 0, 10, SH, Color.BLACK, a); px(SW - (i + 1) * 10, 0, 10, SH, Color.BLACK, a);
        }
        float L = 38, T = 3, in = 12;
        px(in, in, L, T, CREAM, 0.5f); px(in, in, T, L, CREAM, 0.5f); px(SW - in - L, in, L, T, CREAM, 0.5f); px(SW - in - T, in, T, L, CREAM, 0.5f);
        px(in, SH - in - T, L, T, CREAM, 0.5f); px(in, SH - in - L, T, L, CREAM, 0.5f);
        px(SW - in - L, SH - in - T, L, T, CREAM, 0.5f); px(SW - in - T, SH - in - L, T, L, CREAM, 0.5f);
    }

    void drawStatic(float amt) {
        for (int i = 0; i < 520 * amt; i++) {
            float g = MathUtils.random(0.3f, 1f);
            px(MathUtils.random(SW), MathUtils.random(SH), MathUtils.random(2f, 9f), MathUtils.random(1f, 3f), tc.set(g, g, g, 1), 0.35f);
        }
        for (int i = 0; i < 4; i++) px(0, MathUtils.random(SH), SW, MathUtils.random(2f, 12f), i % 2 == 0 ? RED_HI : CREAM, 0.12f);
        px(0, 0, SW, SH, RED, 0.08f + 0.05f * MathUtils.sin(time * 12));
    }

    // =====================================================================
    //  SIMULATION (shared by single player and multiplayer)
    // =====================================================================
    void resetWorld() {
        enemies.clear(); towers.clear(); shots.clear(); parts.clear(); spawnQueue.clear();
        barnHealth = 100; enemySpeedMul = towerSpeedMul = towerDmgMul = 1; waveActive = waveEnded = false;
        killsThisWave = reachedThisWave = p1Points = p2Points = 0; gameOver = false; barnShake = 0;
    }

    void startWave(ArrayList<Enemy> queue, float gap) {
        spawnQueue.clear(); spawnQueue.addAll(queue); spawnGap = gap; spawnTimer = 0;
        killsThisWave = reachedThisWave = 0; waveActive = true; waveEnded = false; play("wave");
    }

    void updateWorld(float dt) {
        barnShake = Math.max(0, barnShake - dt);
        // 1) spawn the next enemy from the queue when the timer runs out
        if (!spawnQueue.isEmpty()) {
            spawnTimer -= dt;
            if (spawnTimer <= 0) {
                Enemy e = spawnQueue.remove(0); path.pointAt(e.dist, tmpP); e.x = tmpP.x; e.y = tmpP.y; enemies.add(e); spawnTimer = spawnGap;
            }
        }
        // 2) move enemies, award survival points, check if they hit the barn
        for (Enemy e : enemies) {
            if (e.dead || e.reached) continue;
            e.animT += dt; e.flash = Math.max(0, e.flash - dt);
            e.dist += e.baseSpeed() * e.speedMul * enemySpeedMul * dt;
            e.surviveTimer += dt;
            while (e.surviveTimer >= 5f) { e.surviveTimer -= 5f; p2Points++; }       // +1 point per 5s alive
            if (e.dist >= path.total) {
                e.reached = true; barnHealth = Math.max(0, barnHealth - e.barnDamage * e.dmgMul);
                p2Points += 10; reachedThisWave++; barnShake = 0.5f; play("barn", 0.9f, 1f); burst(BARN_X - 40, BARN_Y, RED_HI, 10);
            } else { path.pointAt(e.dist, tmpP); e.x = tmpP.x; e.y = tmpP.y; }
        }
<<<<<<< HEAD
        // 3) towers pick the enemy furthest along the path inside their range
        for (Tower t : towers) {
            t.animT += dt; t.shootT = Math.max(0, t.shootT - dt); t.cooldown = Math.max(0, t.cooldown - dt);
            t.target = findTarget(t);
            if (t.target != null && t.cooldown <= 0) fire(t);
=======
        
        // hack overlay
        if (hacked) {
            for (int i = 0; i < 400; i++) rc(rnd.nextInt(W), rnd.nextInt(680), 2 + rnd.nextInt(30), 2, new Color(1, 1, 1, .25f + rnd.nextFloat() * .3f));
            rc(390, 300, 500, 90, new Color(0, 0, 0, .8f));
            txt("HACKED!  Click / SPACE to fill the bar!", W / 2f, 380, 1.4f, Color.RED, true);
            bar(410, 315, 460, 30, hackBar / 100f, Color.CYAN);
>>>>>>> dbed57b4f2e9586fb119427d43c696342e57d0f2
        }
        // 4) projectiles home in on their targets
        for (Shot s : shots) {
            if (s.target.dead || s.target.reached) { s.done = true; continue; }
            float dx = s.target.x - s.x, dy = s.target.y - s.y, d = (float) Math.hypot(dx, dy), step = 430 * dt;
            s.t += dt;
            if (d <= step + 6) { damageEnemy(s.target, s.dmg); s.done = true; } else { s.x += dx / d * step; s.y += dy / d * step; }
        }
        for (Particle p : parts) { p.life -= dt; p.x += p.vx * dt; p.y += p.vy * dt; p.vy -= 260 * dt; }
        enemies.removeIf(en -> en.dead || en.reached); shots.removeIf(sh -> sh.done); parts.removeIf(pa -> pa.life <= 0);
        if (waveActive && spawnQueue.isEmpty() && enemies.isEmpty()) { waveActive = false; waveEnded = true; }
    }

    Enemy findTarget(Tower t) {
        Enemy best = null; float r = t.range();
        for (Enemy e : enemies) {
            if (e.dead || e.reached) continue;
            if (Math.hypot(e.x - t.x, e.y - t.y) <= r && (best == null || e.dist > best.dist)) best = e;
        }
        return best;
    }

    void fire(Tower t) {
        float iv = effInterval(t); t.cooldown = iv; t.shootDur = Math.min(0.28f, iv); t.shootT = t.shootDur;
        float dmg = t.damage() * towerDmgMul * (t.sabotaged ? 0.5f : 1f);
        shots.add(new Shot(t.type, t.x, t.y + 16, t.target, dmg));
        if (t.type == TowerType.SCARECROW) play("crow", 0.45f, MathUtils.random(0.9f, 1.15f));
        else if (t.type == TowerType.MICROWAVE) play("fire", 0.45f, 1f);
        else play("fork", 0.3f, MathUtils.random(0.9f, 1.2f));
    }

    void damageEnemy(Enemy e, float dmg) {
        e.hp -= dmg; e.flash = 0.12f; e.hits++; play("hit", 0.35f, MathUtils.random(0.9f, 1.3f));
        if (e.hits % 5 == 0) p1Points++;                          // +1 point for every 5 hits
        if (e.hp <= 0 && !e.dead) { e.dead = true; killsThisWave++; p1Points += 5; burst(e.x, e.y + 14, CREAM, 14); play("pop", 0.6f, MathUtils.random(0.9f, 1.2f)); }
    }

    /** Popcorn-style particle burst. */
    void burst(float x, float y, Color c, int n) {
        for (int i = 0; i < n; i++)
            parts.add(new Particle(x, y, MathUtils.random(-90f, 90f), MathUtils.random(40f, 170f), MathUtils.random(0.4f, 0.8f), MathUtils.random(2.5f, 5f), i % 3 == 0 ? GOLD : c));
    }

    /** A tower may be built on the field if it is inside the map, off the path, and not on the barn or another tower. */
    boolean canPlace(float wx, float wy) {
        if (wx < 24 || wx > WW - 24 || wy < 24 || wy > WH - 70) return false;
        if (path.distanceTo(wx, wy) < 40) return false;
        if (Math.hypot(wx - BARN_X, wy - BARN_Y) < 62) return false;
        for (Tower t : towers) if (Math.hypot(t.x - wx, t.y - wy) < 34) return false;
        return true;
    }

    // =====================================================================
    //  MAIN LOOP + SCREEN ROUTING
    // =====================================================================
    boolean rawClick;

    @Override public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.05f); time += dt;
        vp.unproject(tmpV.set(Gdx.input.getX(), Gdx.input.getY())); mx = tmpV.x; my = tmpV.y;
        rawClick = clicked = Gdx.input.isButtonJustPressed(Input.Buttons.LEFT); rightClicked = Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT);
        if (just(Input.Keys.M)) { muted = !muted; if (muted) music.pause(); else music.play(); }
        ScreenUtils.clear(DARK);
        vp.apply(); batch.setProjectionMatrix(cam.combined); batch.begin();
        switch (screen) {
            case MENU: drawMenu(dt); break;
            case HELP: drawHelp(); break;
            case INTRO: drawIntro(dt); break;
            case SP: drawSP(dt); break;
            case MP: drawMP(dt); break;
        }
        if (fade > 0) { px(0, 0, SW, SH, Color.BLACK, fade); fade = Math.max(0, fade - dt * 2.2f); }
        batch.setColor(Color.WHITE); batch.end();
        hoverPrev = hoverNow; hoverNow = 0;
    }

    void go(Screen s) { screen = s; fade = 1; }

    // =====================================================================
    //  MENU / HELP / INTRO
    // =====================================================================
    void drawMenu(float dt) {
        setMap(1.6f, 0, -150);
        menuSpawn -= dt;
        if (menuSpawn <= 0) { menuSpawn = 1.5f; menuEnemies.add(new Enemy(EnemyType.values()[MathUtils.random(2)], 0, 0)); }
        for (Enemy e : menuEnemies) { e.dist += 70 * dt; e.animT += dt; path.pointAt(e.dist, tmpP); e.x = tmpP.x; e.y = tmpP.y; }
        menuEnemies.removeIf(en -> en.dist >= path.total);
        drawField(); for (Enemy e : menuEnemies) drawEnemy(e); drawBarn();
        px(0, 0, SW, SH, DARK, 0.5f); drawCamOverlay();
        String title = "CYBERCORN"; float sc = 5.4f, w = textW(title, sc), g = MathUtils.sin(time * 9) > 0.96f ? MathUtils.random(-9f, 9f) : 0;
        text(title, 640 - w / 2 - 5 + g, 640, sc, RED_HI); text(title, 640 - w / 2 + 5 - g, 636, sc, SLATE.cpy().lerp(Color.WHITE, 0.45f)); text(title, 640 - w / 2, 640, sc, CREAM);
        textC("THE REVENGE OF THE POPCORN", 640, 548, 1.6f, GOLD);
        px(440, 520, 400, 3, AMBER, 1);
        if (button("SINGLE PLAYER", 470, 420, 340, 58, OLIVE, true, 1.6f)) startSP();
        if (button("MULTIPLAYER", 470, 345, 340, 58, RED, true, 1.6f)) startMP();
        if (button("INSTRUCTIONS", 470, 270, 340, 58, NAVY, true, 1.6f)) { helpScroll = 0; go(Screen.HELP); }
        textC("M = mute   |   Java + LibGDX", 640, 60, 1.0f, CREAM.cpy().lerp(SLATE, 0.4f));
    }

    ArrayList<String> helpText(int tab) {
        ArrayList<String> L = new ArrayList<String>();
        if (tab == 0) {
            L.add("# THE GOAL"); L.add("The corn has gone half robot and wants revenge on the old farmer who turned its cousins into popcorn! Stop every wave before it reaches your barn. You start on wave 1 with $50 and a barn with 100 health. Survive all 15 waves to win. If the barn's health hits 0, the farm falls.");
            L.add("# THE SCREEN"); L.add("The game looks like a security-camera feed. Top-left shows the wave number and your money. Top-right is the PLAY button, which starts the next wave (x1/x2 changes game speed). The side panel on the right lists the towers you can buy plus the Security booster. Click the arrow tab on its edge to hide it or bring it back. Your barn sits on the right with its health bar underneath, and the path winds toward it from the left.");
            L.add("# BUYING AND PLACING TOWERS"); L.add("Click a tower card (or press 1, 2, 3), then move the mouse over the field. A semi-transparent circle shows the tower's range: green means you can build, red means the spot is blocked. Left-click to build. Towers can't go on the path, the barn, or another tower. Right-click or ESC cancels; hold SHIFT to keep placing.");
            L.add("# TOWER STATS"); L.add("Click any tower you've built and a menu slides in from the left showing its description, range, speed, damage, upgrade stats, upgrade cost and sell price. Each tower can be upgraded 5 times.");
            L.add("- Scarecrow ($30): summons crows. Range 40, a shot every 0.7 s, damage 10. Upgrade $40: +5 range, +5 damage.");
            L.add("- Microwave ($40): shoots balls of fire. Range 30, 1 s per shot, damage 15. Upgrade $45: +3 range, +3 damage.");
            L.add("- Farmer ($60): throws pitchforks. Range 55, 0.3 s per shot, damage 5. Upgrade $50: +3 range, +5 damage.");
            L.add("# THE ENEMIES"); L.add("- Easy corn (20% robot): 40 health, 5 barn damage, speed 15.");
            L.add("- Medium corn (50% robot): 75 health, 10 barn damage, speed 10.");
            L.add("- Hard corn (80% robot): 150 health, 15 barn damage, speed 5.");
            L.add("Waves get bigger and meaner as you go, and every 5 waves all enemies upgrade automatically (+health, +barn damage, +speed). Each enemy that reaches the barn takes away that much barn health.");
            L.add("# MONEY"); L.add("After each wave you earn $40 plus $5 for every enemy you popped. Spend it wisely!");
            L.add("# THE LAPTOP: HACKING AND SECURITY"); L.add("About every 15 seconds during a wave you get hacked: all your towers fire at half speed and half damage, enemies move at double speed, and the screen fills with static. A bar appears. Mash the left mouse button or SPACE to fill it before it drains! Buy the Security booster (under the towers) to add 5 seconds between hacks. It can be bought up to 5 times.");
            L.add("# SHORTCUTS"); L.add("1/2/3 pick a tower, ESC cancels, M mutes the sound.");
        } else {
            L.add("# THE GOAL"); L.add("Two players share one keyboard. Player 1 (left) defends the barn with towers. Player 2 (right) sends robot corn to wreck it. The game lasts 5 waves and whoever has the most damage points at the end wins. If the barn's health reaches 0, Player 2 wins immediately.");
            L.add("# DAMAGE POINTS"); L.add("Player 2 earns 1 point for every 5 seconds an enemy survives and 10 points whenever an enemy reaches the barn. Player 1 earns 1 point every time they hit an enemy 5 times and 5 points for every enemy they kill.");
            L.add("# BUY PHASE"); L.add("Both players start with $50 and the barn has 100 health. Every wave begins with 2 minutes of buying. Press READY to lock in what you bought. Anything you haven't confirmed when the clock runs out is cancelled and refunded. Towers and enemies carry over to every later wave (even enemies that died). Boosters only last one wave, and you can buy each booster once per wave. Stats appear under each list, no click needed. When both players are ready, the panels close and the wave begins!");
            L.add("# PLAYER 1 - TOWERS (WASD)"); L.add("W/A move up the list, S/D move down, E selects, F switches between the Towers and Upgrades tabs. Choosing a tower enters placement mode: W/S change the row number, A/D change the column letter (like D5), E builds it, Q cancels. The Upgrades tab lists your towers so you can upgrade them.");
            L.add("# PLAYER 2 - ENEMIES (ARROW KEYS)"); L.add("The arrow keys move through the lists, ENTER selects or buys, and / switches between the Enemies and Upgrades tabs. Each purchase adds one enemy to your army, and enemies come out in the order you bought them. Upgrades apply to every enemy of that type.");
            L.add("- Easy $30 (upgrade $40): 40 hp, 5 barn damage, speed 15. Upgrade +10 hp, +10 dmg, +3 speed.");
            L.add("- Medium $40 (upgrade $45): 75 hp, 10 barn damage, speed 10. Upgrade +25 hp, +15 dmg, +3 speed.");
            L.add("- Hard $60 (upgrade $50): 150 hp, 15 barn damage, speed 5. Upgrade +45 hp, +30 dmg, +3 speed.");
            L.add("# PLAYER 1 BOOSTERS"); L.add("- Sabotage $50: two random enemies go slower and do less damage.");
            L.add("- Slow Down $50: every enemy moves at half speed.");
            L.add("- Fire Up $60: your towers shoot twice as fast.");
            L.add("# PLAYER 2 BOOSTERS"); L.add("- Sabotage $50: one random tower shoots slower and does less damage.");
            L.add("- Speed Boost $50: every enemy moves at double speed.");
            L.add("- Teleportation $60: enemies spawn at the half-way point of the path.");
            L.add("# HACKED AND SECURITY (BOTH PLAYERS)"); L.add("Hacked ($40) forces the other player into a button-mashing minigame during buy time: mash your select key (E or ENTER) until the bar is full. It just wastes their time. Security ($20) is a one-use shield: if you get hacked while holding it, the hack bounces back to the other player. If both players have Security, nobody gets hacked.");
            L.add("# REWARDS"); L.add("After each wave both players get $40. Player 1 also gets $5 per enemy killed, and Player 2 gets $5 per enemy that reached the barn.");
        }
        return L;
    }

    void drawHelp() {
        setMap(1.6f, 0, -150); drawField(); px(0, 0, SW, SH, DARK, 0.8f);
        float px0 = 90, py0 = 36, pw = 1100, ph = 648, top = 560, bottom = 112, tx = 140, tw = 960;
        px(px0 - 3, py0 - 3, pw + 6, ph + 6, AMBER, 1); px(px0, py0, pw, ph, PANEL, 1);
        ArrayList<String> L = helpText(helpTab);
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) helpScroll += 7; if (Gdx.input.isKeyPressed(Input.Keys.UP)) helpScroll -= 7;
        float y = top + helpScroll, total = 0;
        for (String s : L) {
            boolean head = s.startsWith("# "); String body = head ? s.substring(2) : s; float sc = head ? 1.35f : 1.0f, h = wrapH(body, tw, sc), gap = head ? 12 : 8;
            if (head) { y -= 10; total += 10; }
            if (y - h < top + 40 && y > bottom - 40) { if (head) text(body, tx, y, sc, GOLD); else wrap(body, tx, y, tw, sc, CREAM); }
            y -= h + gap; total += h + gap;
        }
        float maxScroll = Math.max(0, total - (top - bottom));
        helpScroll = MathUtils.clamp(helpScroll, 0, maxScroll);
        px(px0, top + 12, pw, 120, PANEL, 1); px(px0, py0, pw, bottom - py0 - 6, PANEL, 1);
        textC("HOW TO PLAY", 640, 676, 2.2f, GOLD); px(tx, top + 8, tw + 20, 2, AMBER, 1);
        if (button("Single Player", 140, 600, 220, 40, helpTab == 0 ? OLIVE : SLATE, true, 1.2f)) { helpTab = 0; helpScroll = 0; }
        if (button("Multiplayer", 380, 600, 220, 40, helpTab == 1 ? RED : SLATE, true, 1.2f)) { helpTab = 1; helpScroll = 0; }
        if (button("BACK", 140, 52, 180, 44, NAVY, true, 1.3f) || just(Input.Keys.ESCAPE)) go(Screen.MENU);
        text("Scroll: mouse wheel or UP/DOWN keys", 760, 84, 0.95f, CREAM.cpy().lerp(SLATE, 0.4f));
        if (maxScroll > 0) { float frac = helpScroll / maxScroll, trackH = top - bottom; px(1150, bottom, 8, trackH, SLATE, 1); px(1150, bottom + (trackH - 50) * (1 - frac), 8, 50, AMBER, 1); }
    }

    static final int INTRO_FRAMES = 75;

    void startSP() {
        try {
            introFrames = new Texture[INTRO_FRAMES];
            for (int i = 0; i < INTRO_FRAMES; i++) {
                introFrames[i] = new Texture(Gdx.files.internal(String.format("intro/f%03d.png", i)));
                introFrames[i].setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            }
            introT = 0; go(Screen.INTRO);
        } catch (Exception ex) { introFrames = null; beginSP(); }     // no intro files? just start the game
    }

    void drawIntro(float dt) {
        introT += dt; int f = (int) (introT * 5);
        if (f >= INTRO_FRAMES || clicked || just(Input.Keys.SPACE) || just(Input.Keys.ENTER) || just(Input.Keys.ESCAPE)) {
            for (Texture t : introFrames) t.dispose();
            introFrames = null; beginSP(); return;
        }
        px(0, 0, SW, SH, Color.BLACK, 1); batch.setColor(Color.WHITE); batch.draw(introFrames[f], 0, 40, 1280, 640);
        drawCamOverlay(); textR("click or SPACE to skip", SW - 40, 34, 1.0f, CREAM);
    }

    // =====================================================================
    //  SINGLE PLAYER
    // =====================================================================
    void beginSP() {
        resetWorld(); money = 50; wave = 1; secLevel = 0; hacked = false; hackBar = 0; hackTimer = hackInterval();
        placingType = null; selected = null; panelOpen = true; panelAnim = 1; popupAnim = 0; fast = false; toastT = 0; go(Screen.SP);
    }

    /** Seconds between hacks: 15s base, +5s per Security level, with a little randomness. */
    float hackInterval() { return (15 + 5 * secLevel) * (0.9f + 0.2f * (float) Math.random()); }
    int securityCost() { return 20 + 10 * secLevel; }
    void toast(String s) { toastText = s; toastT = 2.5f; }

    void startSpWave() {
        ArrayList<Enemy> q = new ArrayList<Enemy>(); int level = (wave - 1) / 5;      // auto-upgrade every 5 waves
        int easy = 3 + wave, medium = wave >= 3 ? wave - 2 : 0, hard = wave >= 6 ? (wave - 4) / 2 : 0, i = 0;
        while (easy > 0 || medium > 0 || hard > 0) {                                     // interleave the three types
            if (easy > 0) { q.add(new Enemy(EnemyType.EASY, level, 0)); easy--; }
            if (i % 2 == 0 && medium > 0) { q.add(new Enemy(EnemyType.MEDIUM, level, 0)); medium--; }
            if (i % 3 == 2 && hard > 0) { q.add(new Enemy(EnemyType.HARD, level, 0)); hard--; }
            i++;
        }
        startWave(q, Math.max(0.35f, 1.0f - wave * 0.04f)); hackTimer = hackInterval(); hacked = false; selected = null; placingType = null;
    }

    void updateSP(float dt) {
        towerSpeedMul = hacked ? 0.5f : 1f; towerDmgMul = hacked ? 0.5f : 1f; enemySpeedMul = hacked ? 2f : 1f;
        float step = dt * (fast ? 2 : 1);
        if (toastT > 0) toastT -= dt;
        if (waveActive) {
            if (!hacked) {
                hackTimer -= step;
                if (hackTimer <= 0) { hacked = true; hackBar = 0.3f; play("hack"); }
            } else {
                hackBar = Math.max(0, hackBar - 0.3f * dt);                         // the bar tries to go down
                if (rawClick || just(Input.Keys.SPACE)) { hackBar += 0.09f; play("click", 0.4f, 1.3f); }
                if (hackBar >= 1f) { hacked = false; hackBar = 0; hackTimer = hackInterval(); play("hackdone"); toast("Hack cleared!"); }
            }
        }
        updateWorld(step);
        if (barnHealth <= 0) { finishSP(false); return; }
        if (waveEnded) {
            waveEnded = false; hacked = false; int reward = 40 + 5 * killsThisWave; money += reward;
            toast("Wave " + wave + " cleared!  +$" + reward); play("buy"); wave++;
            if (wave > SP_WAVES) finishSP(true);
        }
    }

    void finishSP(boolean win) {
        gameOver = true; waveActive = false; hacked = false; endLines.clear();
        endTitle = win ? "THE FARM IS SAFE!" : "THE BARN HAS FALLEN"; endSub = win ? "All 15 waves of robot corn defeated." : "The corn got its revenge...";
        endLines.add("Waves cleared: " + (win ? SP_WAVES : wave - 1) + " / " + SP_WAVES); endLines.add("Barn health left: " + (int) Math.ceil(barnHealth)); endLines.add("Towers built: " + towers.size());
        play(win ? "win" : "lose");
    }

    void drawGhost(TowerType tt, float wx, float wy, boolean ok) {
        float r = tt.range * RANGE_SCALE * mapS;
        circle(sx(wx), sy(wy), r, ok ? OLIVE_HI : RED_HI, 0.25f); ring(sx(wx), sy(wy), r, ok ? OLIVE_HI : RED_HI, 0.85f);
        sprite(towerAnims[tt.ordinal()][0].frames[0], sx(wx), sy(wy) + 15 * mapS, 54 * mapS, 54 * mapS, ok ? 0.8f : 0.45f);
    }

    void drawSP(float dt) {
        setMap(1.2f, 20, 0);
        boolean c0 = clicked; if (gameOver || hacked) clicked = false;
        if (!gameOver) updateSP(dt);
        if (!gameOver && !hacked) {
            if (just(Input.Keys.NUM_1)) pickTower(TowerType.SCARECROW); if (just(Input.Keys.NUM_2)) pickTower(TowerType.MICROWAVE); if (just(Input.Keys.NUM_3)) pickTower(TowerType.FARMER);
            if (just(Input.Keys.ESCAPE) || rightClicked) { placingType = null; selected = null; }
        }
        popupAnim = approach(popupAnim, (selected != null || placingType != null) ? 1 : 0, dt * 5); panelAnim = approach(panelAnim, panelOpen ? 1 : 0, dt * 4);
        float wx = (mx - mapOX) / mapS, wy = (my - mapOY) / mapS;
        boolean overUI = my > SH - 58 || mx > SW - 280 * panelAnim - 32 || (popupAnim > 0.01f && mx > SW - 320 * popupAnim && my > 108 && my < 612);
        drawField(); drawBarn(); drawEntities();
        if (selected != null) ring(sx(selected.x), sy(selected.y) + 12 * mapS, 24 * mapS, GOLD, 0.9f);
        if (placingType != null && !overUI && !gameOver) drawGhost(placingType, wx, wy, canPlace(wx, wy) && money >= placingType.cost);
        drawCamOverlay();
        if (hacked) drawStatic(1f);
        drawSpTopBar(); drawSpPanel(); drawSpPopup();
        // clicks on the map: build a tower or select an existing one
        if (clicked && !overUI) {
            if (placingType != null) {
                if (!canPlace(wx, wy)) { play("error"); toast("You can't build there!"); }
                else if (money < placingType.cost) { play("error"); toast("Not enough money!"); }
                else {
                    towers.add(new Tower(placingType, wx, wy)); money -= placingType.cost; play("place"); play("buy"); burst(wx, wy, OLIVE_HI, 8);
                    if (!Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)) placingType = null;
                }
            } else {
                selected = null;
                for (Tower t : towers) if (Math.hypot(t.x - wx, t.y + 12 - wy) < 28) selected = t;
                if (selected != null) play("click");
            }
        }
        if (hacked) drawHackBox(hackBar, "Mash CLICK or SPACE to fill the bar!");
        clicked = c0;
        if (gameOver) drawEndOverlay();
    }

    void pickTower(TowerType tt) {
        if (placingType == tt) { placingType = null; return; }
        placingType = tt; selected = null; play("click");
    }

    void drawSpTopBar() {
        px(0, SH - 58, SW, 58, SLATE, 0.95f); px(0, SH - 60, SW, 3, AMBER, 1);
        text("WAVE " + Math.min(wave, SP_WAVES) + " / " + SP_WAVES, 28, SH - 14, 1.7f, CREAM); text("$" + money, 270, SH - 12, 1.9f, GOLD);
        if ((int) (time * 1.5f) % 2 == 0) circle(500, SH - 29, 7, RED_HI, 1);
        text("REC  CAM-01", 516, SH - 20, 1.1f, CREAM);
        if (button(waveActive ? "WAVE RUNNING" : "PLAY  >", SW - 214, SH - 52, 196, 42, OLIVE, !waveActive && !gameOver, 1.25f)) startSpWave();
        if (button(fast ? "x2" : "x1", SW - 284, SH - 52, 56, 42, fast ? AMBER : NAVY, true, 1.25f)) fast = !fast;
        if (toastT > 0) textC(toastText, 640 - 100, SH - 74, 1.4f, new Color(GOLD.r, GOLD.g, GOLD.b, Math.min(1f, toastT)));
    }

    void drawSpPanel() {
        float pw = 280, x = SW - pw * panelAnim;
        if (button(panelOpen ? ">" : "<", x - 30, 300, 30, 80, AMBER, true, 1.5f)) panelOpen = !panelOpen;
        if (panelAnim < 0.01f) return;
        px(x - 3, 0, pw + 3, SH - 60, AMBER, 1); px(x, 0, pw, SH - 60, PANEL, 0.97f);
        textC("TOWERS", x + pw / 2, SH - 78, 1.5f, GOLD);
        for (int i = 0; i < 3; i++) {
            TowerType tt = TowerType.values()[i]; float cy = 500 - i * 88; boolean hover = inside(x + 10, cy, pw - 20, 80), sel = placingType == tt, afford = money >= tt.cost;
            panel(x + 10, cy, pw - 20, 80, sel ? OLIVE : hover ? NAVY.cpy().lerp(Color.WHITE, 0.12f) : NAVY, sel ? GOLD : hover ? CREAM : DARK, 1);
            sprite(towerAnims[i][0].frames[0], x + 50, cy + 40, 66, 66, afford ? 1f : 0.5f);
            text(tt.label, x + 92, cy + 72, 1.25f, CREAM); text("$" + tt.cost, x + 92, cy + 47, 1.4f, afford ? GOLD : RED_HI);
            text("Rng " + tt.range + "  Spd " + tt.interval + "s  Dmg " + tt.damage, x + 92, cy + 24, 0.78f, CREAM.cpy().lerp(SLATE, 0.3f));
            if (hover && clicked) { clicked = false; pickTower(tt); }
        }
        textC("BOOSTERS", x + pw / 2, 306, 1.4f, GOLD);
        float cy = 206; boolean maxed = secLevel >= 5, afford = money >= securityCost(), hover = inside(x + 10, cy, pw - 20, 80);
        panel(x + 10, cy, pw - 20, 80, hover ? NAVY.cpy().lerp(Color.WHITE, 0.12f) : NAVY, hover ? CREAM : DARK, 1);
        ring(x + 50, cy + 48, 14, AMBER, 1); px(x + 36, cy + 22, 28, 24, AMBER, 1); px(x + 47, cy + 29, 6, 9, DARK, 1);
        text("Security  Lv " + secLevel + "/5", x + 82, cy + 72, 1.15f, CREAM);
        text("+5s between hacks", x + 82, cy + 48, 0.85f, CREAM.cpy().lerp(SLATE, 0.2f));
        text(maxed ? "MAX LEVEL" : "$" + securityCost(), x + 82, cy + 28, 1.25f, maxed ? OLIVE_HI : afford ? GOLD : RED_HI);
        if (hover && clicked) {
            clicked = false;
            if (maxed) { play("error"); toast("Security is maxed out!"); }
            else if (!afford) { play("error"); toast("Not enough money!"); }
            else { money -= securityCost(); secLevel++; play("upgrade"); toast("Security up! Hacks are now " + (15 + 5 * secLevel) + "s apart"); }
        }
        text("Left-click: build / select", x + 18, 150, 0.85f, CREAM.cpy().lerp(SLATE, 0.2f));
        text("Right-click or ESC: cancel", x + 18, 130, 0.85f, CREAM.cpy().lerp(SLATE, 0.2f));
        text("Mash click/SPACE when hacked!", x + 18, 110, 0.85f, RED_HI);
    }

    void drawSpPopup() {
        if (popupAnim < 0.01f) return;
        TowerType tt = selected != null ? selected.type : placingType; if (tt == null) return;
        float pw = 320, x = SW - pw * popupAnim, y = 108, h = 504;
        px(x - 3, y - 3, pw + 6, h + 6, AMBER, 1); px(x, y, pw, h, PANEL, 0.97f);
        if (button("X", x + pw - 44, y + h - 44, 34, 34, RED, true, 1.2f)) { selected = null; placingType = null; }
        sprite(towerAnims[tt.ordinal()][0].frames[0], x + 52, y + h - 52, 76, 76, 1);
        text(tt.label, x + 100, y + h - 14, 1.6f, GOLD);
        text(selected != null ? "Level " + selected.level + " / " + MAX_TOWER_LEVEL : "New tower", x + 100, y + h - 44, 1.1f, CREAM);
        float ly = y + h - 100; ly -= wrap(tt.desc, x + 18, ly, pw - 36, 1.0f, CREAM) + 14;
        int lvl = selected != null ? selected.level : 0;
        int rangeNow = tt.range + tt.rangeUp * lvl, dmgNow = tt.damage + tt.damageUp * lvl; boolean maxed = selected != null && selected.maxed();
        String[] lines = {"Range: " + rangeNow + (maxed ? "" : "  >  " + (rangeNow + tt.rangeUp)), "Speed: " + tt.interval + " s per shot", "Damage: " + dmgNow + (maxed ? "" : "  >  " + (dmgNow + tt.damageUp)),
                "Build cost: $" + tt.cost, maxed ? "Upgrade: MAX LEVEL" : "Upgrade cost: $" + tt.upgradeCost, "Per upgrade: +" + tt.rangeUp + " range, +" + tt.damageUp + " damage"};
        for (String s : lines) { text(s, x + 18, ly, 1.1f, CREAM); ly -= 28; }
        if (selected != null) {
            text("Sell value: $" + selected.sellValue(), x + 18, ly, 1.1f, GOLD);
            boolean can = !maxed && money >= tt.upgradeCost && !gameOver;
            if (button(maxed ? "MAX LEVEL" : "UPGRADE  $" + tt.upgradeCost, x + 18, y + 80, pw - 36, 46, OLIVE, !maxed, 1.2f)) {
                if (can) { money -= tt.upgradeCost; selected.level++; selected.spent += tt.upgradeCost; play("upgrade"); burst(selected.x, selected.y + 20, GOLD, 10); }
                else { play("error"); toast("Not enough money!"); }
            }
            if (button("SELL  $" + selected.sellValue(), x + 18, y + 22, pw - 36, 46, RED, true, 1.2f)) {
                money += selected.sellValue(); towers.remove(selected); selected = null; play("sell");
            }
        } else text("Click the map to build it  ($" + tt.cost + ")", x + 18, y + 60, 1.0f, GOLD);
    }

    void drawHackBox(float frac, String hint) {
        float w = 560, h = 200, x = 640 - w / 2, y = 260;
        panel(x, y, w, h, DARK, RED_HI, 0.96f);
        textC("!! SYSTEM HACKED !!", 640, y + h - 20, 2.3f, RED_HI);
        textC(hint, 640, y + h - 74, 1.2f, CREAM);
        bar(x + 30, y + 32, w - 60, 36, frac);
    }

    void drawEndOverlay() {
        px(0, 0, SW, SH, Color.BLACK, 0.68f);
        float w = 720, h = 400, x = 640 - w / 2, y = 160; panel(x, y, w, h, PANEL, AMBER, 1);
        boolean good = endTitle.contains("SAFE") || endTitle.contains("WINS");
        textC(endTitle, 640, y + h - 28, 3.0f, good ? GOLD : RED_HI);
        textC(endSub, 640, y + h - 96, 1.3f, CREAM);
        float ly = y + h - 150; for (String s : endLines) { textC(s, 640, ly, 1.25f, CREAM); ly -= 32; }
        if (button("PLAY AGAIN", x + 50, y + 36, 280, 58, OLIVE, true, 1.4f)) { if (screen == Screen.SP) beginSP(); else beginMP(); }
        if (button("MAIN MENU", x + w - 330, y + 36, 280, 58, NAVY, true, 1.4f)) { gameOver = false; go(Screen.MENU); }
    }

    // =====================================================================
    //  MULTIPLAYER  (Player 1 = towers on WASD, Player 2 = corn on arrow keys)
    // =====================================================================
    static final float PW = 240;                      // side panel width
    String interText = "";

    void startMP() { beginMP(); }

    void resetPlayer(Player p) {
        p.money = 50; p.tab = 0; p.security = 0; p.points = 0; p.ready = false; p.hacked = false; p.hackBar = 0; p.toastT = 0; p.toast = "";
        p.sel[0] = 0; p.sel[1] = 0; p.pending.clear();
        for (int i = 0; i < p.boughtBoost.length; i++) p.boughtBoost[i] = false;
    }

    void beginMP() {
        resetWorld(); resetPlayer(p1); resetPlayer(p2); roster.clear();
        for (int i = 0; i < 3; i++) enemyLevel[i] = 0;
        for (int i = 0; i < 5; i++) { b1Active[i] = false; b2Active[i] = false; }
        mpWave = 1; mpPhase = 0; buyTimer = 120; mpPanel = 1; p1Placing = false; curCol = 9; curRow = 6;
        setMap(1.0f, 240, 45); go(Screen.MP);
    }

    void toast(Player p, String s) { p.toast = s; p.toastT = 2.8f; }

    String cellLabel(int col, int row) { return COL_LETTERS.substring(col, col + 1) + (row + 1); }

    /** Turns a label like "D5" back into world coordinates (uses String methods), or null if the label is invalid. */
    float[] cellCenter(String label) {
        if (label == null || label.length() < 2) return null;
        int col = COL_LETTERS.indexOf(label.substring(0, 1)), row;
        try { row = Integer.parseInt(label.substring(1)) - 1; } catch (NumberFormatException ex) { return null; }
        if (col < 0 || row < 0 || row >= ROWS) return null;
        return new float[]{col * CELL + CELL / 2f, row * CELL + CELL / 2f};
    }

    String labelOf(Tower t) { return cellLabel(MathUtils.clamp((int) (t.x / CELL), 0, COLS - 1), MathUtils.clamp((int) (t.y / CELL), 0, ROWS - 1)); }

    /** Towers sorted by grid label (A1, A2, B3 ...) using String.compareTo. */
    ArrayList<Tower> sortedTowers() {
        ArrayList<Tower> list = new ArrayList<Tower>(towers);
        Collections.sort(list, (a, b) -> labelOf(a).compareTo(labelOf(b)));
        return list;
    }

    void updateMP(float dt) {
        mpPanel = approach(mpPanel, mpPhase == 0 ? 1 : 0, dt * 2.2f);
        if (p1.toastT > 0) p1.toastT -= dt; if (p2.toastT > 0) p2.toastT -= dt;
        if (gameOver) return;
        if (mpPhase == 0) {
            buyTimer -= dt;
            handleMpKeys(p1, 0, Input.Keys.W, Input.Keys.S, Input.Keys.A, Input.Keys.D, Input.Keys.E, Input.Keys.F, Input.Keys.Q);
            handleMpKeys(p2, 1, Input.Keys.UP, Input.Keys.DOWN, Input.Keys.LEFT, Input.Keys.RIGHT, Input.Keys.ENTER, Input.Keys.SLASH, Input.Keys.BACKSPACE);
            for (Tower t : towers) t.animT += dt;
            if ((p1.ready && p2.ready) || buyTimer <= 0) {
                if (!p1.ready) discardPending(p1);               // unconfirmed purchases don't count
                if (!p2.ready) discardPending(p2);
                beginMpWave();
            }
        } else if (mpPhase == 1) {
            updateWorld(dt);
            if (barnHealth <= 0) finishMp();
            else if (waveEnded) endMpWave();
        } else {
            updateWorld(dt); interTimer -= dt;
            if (interTimer <= 0) {
                if (mpWave > MP_WAVES) finishMp();
                else { mpPhase = 0; buyTimer = 120; p1.ready = p2.ready = false; for (int i = 0; i < 5; i++) { p1.boughtBoost[i] = false; p2.boughtBoost[i] = false; } }
            }
        }
    }

    void discardPending(Player p) {
        for (int k = p.pending.size() - 1; k >= 0; k--) { Purchase pu = p.pending.get(k); pu.undo.run(); p.money += pu.cost; }
        p.pending.clear(); if (p == p1) p1Placing = false;
        toast(p, "Time's up! Unconfirmed items were refunded.");
    }

    void beginMpWave() {
        mpPhase = 1; p1Placing = false; p1.hacked = p2.hacked = false; p1.hackBar = p2.hackBar = 0;
        ArrayList<Enemy> q = new ArrayList<Enemy>(); float startDist = b2Active[2] ? path.total / 2f : 0f;      // Teleportation
        for (int idx : roster) q.add(new Enemy(EnemyType.values()[idx], enemyLevel[idx], startDist));
        enemySpeedMul = 1f; if (b1Active[1]) enemySpeedMul *= 0.5f; if (b2Active[1]) enemySpeedMul *= 2f;       // Slow Down / Speed Boost
        towerSpeedMul = b1Active[2] ? 2f : 1f; towerDmgMul = 1f;                                                  // Fire Up
        if (b1Active[0] && !q.isEmpty()) {                                                                        // P1 Sabotage: two random enemies
            ArrayList<Enemy> copy = new ArrayList<Enemy>(q); Collections.shuffle(copy);
            for (int k = 0; k < Math.min(2, copy.size()); k++) { copy.get(k).speedMul = 0.6f; copy.get(k).dmgMul = 0.5f; }
        }
        for (Tower t : towers) t.sabotaged = false;
        if (b2Active[0] && !towers.isEmpty()) towers.get(MathUtils.random(towers.size() - 1)).sabotaged = true;   // P2 Sabotage: one random tower
        startWave(q, 0.8f);
    }

    void endMpWave() {
        waveEnded = false; int g1 = 40 + 5 * killsThisWave, g2 = 40 + 5 * reachedThisWave; p1.money += g1; p2.money += g2;
        interText = "WAVE " + mpWave + " COMPLETE|P1 killed " + killsThisWave + " corn  (+$" + g1 + ")|" + reachedThisWave + " reached the barn  (P2 +$" + g2 + ")";
        for (int i = 0; i < 5; i++) { b1Active[i] = false; b2Active[i] = false; }
        enemySpeedMul = towerSpeedMul = towerDmgMul = 1f; for (Tower t : towers) t.sabotaged = false;
        mpWave++; mpPhase = 2; interTimer = 3.2f; play("buy");
    }

    void finishMp() {
        gameOver = true; waveActive = false; endLines.clear(); p1.points = p1Points; p2.points = p2Points;
        boolean barnDead = barnHealth <= 0;
        if (barnDead || p2Points > p1Points) { endTitle = "PLAYER 2 WINS!"; endSub = barnDead ? "The barn was destroyed!" : "The corn out-scored the towers."; }
        else if (p1Points > p2Points) { endTitle = "PLAYER 1 WINS!"; endSub = "The barn survived all " + MP_WAVES + " waves!"; }
        else { endTitle = "IT'S A TIE!"; endSub = "Evenly matched, farmer vs. corn."; }
        endLines.add("Player 1 (towers): " + p1Points + " points"); endLines.add("Player 2 (corn): " + p2Points + " points"); endLines.add("Barn health left: " + (int) Math.ceil(barnHealth));
        play(endTitle.equals("PLAYER 2 WINS!") ? "lose" : "win");
    }

    // ---------- input handling for the buy phase ----------
    void handleMpKeys(Player p, int who, int kUp, int kDown, int kLeft, int kRight, int kSel, int kTab, int kCancel) {
        if (p.hacked) {                                               // minigame: mash the select key
            if (just(kSel)) {
                p.hackBar += 0.075f; play("click", 0.5f, 1.2f);
                if (p.hackBar >= 1f) { p.hacked = false; p.hackBar = 0; play("hackdone"); toast(p, "Hack cleared!"); }
            }
            return;
        }
        if (p.ready) return;
        if (who == 0 && p1Placing) {                                  // placement mode: letters / numbers
            if (just(kUp)) curRow = Math.min(ROWS - 1, curRow + 1);
            if (just(kDown)) curRow = Math.max(0, curRow - 1);
            if (just(kLeft)) curCol = Math.max(0, curCol - 1);
            if (just(kRight)) curCol = Math.min(COLS - 1, curCol + 1);
            if (just(kSel)) confirmPlacement();
            if (just(kCancel) || just(kTab)) { p1Placing = false; play("click"); }
            return;
        }
        if (just(kTab)) { p.tab = 1 - p.tab; play("click"); return; }
        int n = p.tab == 0 ? 9 : (who == 0 ? towers.size() : 3);
        if (n == 0) return;
        p.sel[p.tab] = MathUtils.clamp(p.sel[p.tab], 0, n - 1);
        if (just(kUp) || just(kLeft)) { p.sel[p.tab] = (p.sel[p.tab] + n - 1) % n; play("hover", 0.4f, 1f); }
        if (just(kDown) || just(kRight)) { p.sel[p.tab] = (p.sel[p.tab] + 1) % n; play("hover", 0.4f, 1f); }
        if (just(kSel)) activate(p, who);
    }

    void activate(Player p, int who) {
        int i = p.sel[p.tab];
        if (p.tab == 0) {
            if (i < 3) { if (who == 0) startPlacing(TowerType.values()[i]); else buyEnemy(i); }
            else if (i < 8) buyBooster(who, i - 3);
            else setReady(p);
        } else if (who == 0) upgradeTowerMp(sortedTowers().get(i));
        else upgradeEnemyMp(i);
    }

    void startPlacing(TowerType t) {
        if (p1.money < t.cost) { toast(p1, "Not enough money for " + t.label); play("error"); return; }
        p1Placing = true; p1PlaceType = t; play("click");
    }

    void confirmPlacement() {
        String label = cellLabel(curCol, curRow); float[] c = cellCenter(label);
        if (c == null || !canPlace(c[0], c[1])) { toast(p1, "Can't build on " + label); play("error"); return; }
        if (p1.money < p1PlaceType.cost) { toast(p1, "Not enough money"); play("error"); return; }
        final Tower t = new Tower(p1PlaceType, c[0], c[1]); t.confirmed = false; towers.add(t); p1.money -= t.type.cost;
        p1.pending.add(new Purchase(t.type.label + " at " + label, t.type.cost, () -> towers.remove(t)));
        p1Placing = false; play("place"); play("buy"); burst(c[0], c[1], OLIVE_HI, 8); toast(p1, t.type.label + " placed at " + label + ". Press READY to confirm.");
    }

    void buyEnemy(int i) {
        EnemyType t = EnemyType.values()[i];
        if (roster.size() >= 40) { toast(p2, "Army is full (40)"); play("error"); return; }
        if (p2.money < t.cost) { toast(p2, "Not enough money"); play("error"); return; }
        p2.money -= t.cost; roster.add(i); final int idx = roster.size() - 1;
        p2.pending.add(new Purchase(t.label, t.cost, () -> roster.remove(idx)));
        play("buy"); toast(p2, "Bought " + t.label + "  (army: " + roster.size() + ")");
    }

    void upgradeTowerMp(Tower t) {
        int cost = t.type.upgradeCost;
        if (t.maxed()) { toast(p1, "Already max level"); play("error"); return; }
        if (p1.money < cost) { toast(p1, "Not enough money"); play("error"); return; }
        p1.money -= cost; t.level++; t.spent += cost;
        p1.pending.add(new Purchase("Upgrade " + t.type.label, cost, () -> { t.level--; t.spent -= cost; }));
        play("upgrade"); toast(p1, t.type.label + " is now level " + t.level);
    }

    void upgradeEnemyMp(int i) {
        EnemyType t = EnemyType.values()[i];
        if (enemyLevel[i] >= MAX_TOWER_LEVEL) { toast(p2, "Already max level"); play("error"); return; }
        if (p2.money < t.upgradeCost) { toast(p2, "Not enough money"); play("error"); return; }
        p2.money -= t.upgradeCost; enemyLevel[i]++;
        p2.pending.add(new Purchase("Upgrade " + t.label, t.upgradeCost, () -> enemyLevel[i]--));
        play("upgrade"); toast(p2, t.label + " upgraded to level " + enemyLevel[i]);
    }

    void buyBooster(int who, int idx) {
        Player me = who == 0 ? p1 : p2; String name = (who == 0 ? P1_BOOST : P2_BOOST)[idx]; int cost = BOOST_COST[idx];
        if (me.boughtBoost[idx]) { toast(me, "Only one " + name + " per wave!"); play("error"); return; }
        if (me.money < cost) { toast(me, "Not enough money"); play("error"); return; }
        me.money -= cost; me.boughtBoost[idx] = true;
        if (idx == 3) fireHack(who);                                   // Hacked: instant effect on the other player
        else if (idx == 4) { me.security++; toast(me, "Security ready (" + me.security + ")"); play("buy"); }
        else {
            final boolean[] flags = who == 0 ? b1Active : b2Active; flags[idx] = true;
            me.pending.add(new Purchase(name, cost, () -> { flags[idx] = false; me.boughtBoost[idx] = false; }));
            play("buy"); toast(me, name + " will last the next wave");
        }
    }

    /** Hack rules: Security reflects the hack back; if both players have Security nobody gets hacked. */
    void fireHack(int who) {
        Player me = who == 0 ? p1 : p2, other = who == 0 ? p2 : p1;
        if (other.security > 0) {
            other.security--;
            if (me.security > 0) { me.security--; toast(me, "Both had Security: hack blocked!"); toast(other, "Hack blocked!"); play("error"); }
            else { me.hacked = true; me.hackBar = 0; toast(me, "Reflected! You got hacked!"); play("hack"); }
        } else { other.hacked = true; other.hackBar = 0; toast(me, "Hacked the other player!"); play("hack"); }
    }

    void setReady(Player p) {
        p.ready = true; p.pending.clear();
        if (p == p1) for (Tower t : towers) t.confirmed = true;
        play("buy"); toast(p, "Locked in! Waiting for the other player...");
    }

    // ---------- drawing ----------
    void drawMP(float dt) {
        updateMP(dt);
        boolean buy = mpPhase == 0; float k = Math.min(1f, dt * 5), ts = buy ? 1.0f : 1.2f, tox = buy ? 240 : 160, toy = buy ? 45 : 0;
        setMap(mapS + (ts - mapS) * k, mapOX + (tox - mapOX) * k, mapOY + (toy - mapOY) * k);
        boolean c0 = clicked; if (gameOver) clicked = false;
        drawField(); drawBarn(); drawEntities();
        if (buy && mpPanel > 0.3f) drawPlacementGrid();
        drawCamOverlay(); drawMpHud();
        float off = PW * (1 - mpPanel);
        if (mpPanel > 0.01f) { drawMpPanel(p1, 0, -off); drawMpPanel(p2, 1, SW - PW + off); }
        if (mpPhase == 2 && !gameOver) {
            String[] parts = interText.split("\\|"); panel(340, 290, 600, 130, DARK, AMBER, 0.95f);
            textC(parts[0], 640, 400, 2.0f, GOLD);
            for (int i = 1; i < parts.length; i++) textC(parts[i], 640, 400 - 30 - i * 26, 1.15f, CREAM);
        }
        clicked = c0;
        if (gameOver) drawEndOverlay();
    }

    void drawPlacementGrid() {
        if (!p1Placing) return;
        float w = COLS * CELL * mapS, h = ROWS * CELL * mapS;
        for (int c = 0; c <= COLS; c++) px(sx(c * CELL), sy(0), 1, h, CREAM, 0.13f);
        for (int r = 0; r <= ROWS; r++) px(sx(0), sy(r * CELL), w, 1, CREAM, 0.13f);
        for (int c = 0; c < COLS; c++) {
            textC(COL_LETTERS.substring(c, c + 1), sx(c * CELL + CELL / 2f), sy(ROWS * CELL) + 20, 0.9f, GOLD);
            for (int r = 0; r < ROWS; r++) if (!canPlace(c * CELL + CELL / 2f, r * CELL + CELL / 2f)) px(sx(c * CELL) + 1, sy(r * CELL) + 1, CELL * mapS - 2, CELL * mapS - 2, RED, 0.18f);
        }
        for (int r = 0; r < ROWS; r++) text(String.valueOf(r + 1), sx(0) - 24, sy(r * CELL + CELL / 2f) + 8, 0.9f, GOLD);
        float cx = curCol * CELL + CELL / 2f, cy = curRow * CELL + CELL / 2f; boolean ok = canPlace(cx, cy) && p1.money >= p1PlaceType.cost;
        px(sx(curCol * CELL), sy(curRow * CELL), CELL * mapS, CELL * mapS, ok ? OLIVE_HI : RED_HI, 0.25f + 0.12f * MathUtils.sin(time * 8));
        drawGhost(p1PlaceType, cx, cy, ok);
    }

    void drawMpHud() {
        float cx = 640, hw = 360; px(cx - hw, SH - 62, hw * 2, 62, SLATE, 0.95f); px(cx - hw, SH - 64, hw * 2, 3, AMBER, 1);
        textC("WAVE " + Math.min(mpWave, MP_WAVES) + " / " + MP_WAVES, cx, SH - 6, 1.7f, CREAM);
        textC(mpPhase == 0 ? "BUY PHASE  " + fmtTime(buyTimer) : mpPhase == 1 ? "WAVE IN PROGRESS" : "WAVE OVER", cx, SH - 36, 1.1f, mpPhase == 0 && buyTimer < 15 ? RED_HI : GOLD);
        text("P1 TOWERS: " + p1Points + " pts", cx - hw + 14, SH - 14, 1.15f, OLIVE_HI); textR("P2 CORN: " + p2Points + " pts", cx + hw - 14, SH - 14, 1.15f, RED_HI);
        if ((int) (time * 1.5f) % 2 == 0) circle(cx - hw + 20, SH - 52, 5, RED_HI, 1);
        text("REC", cx - hw + 30, SH - 46, 0.8f, CREAM);
    }

    String rowLabel(int who, int i) {
        if (i < 3) return who == 0 ? TowerType.values()[i].label : EnemyType.values()[i].label;
        if (i < 8) return (who == 0 ? P1_BOOST : P2_BOOST)[i - 3];
        return "READY";
    }
    int rowCost(int who, int i) { return i < 3 ? (who == 0 ? TowerType.values()[i].cost : EnemyType.values()[i].cost) : i < 8 ? BOOST_COST[i - 3] : 0; }

    void drawRow(float x, float y, float w, float h, boolean sel, Color c, String label, String right, TextureRegion icon, boolean dim) {
        if (sel) px(x - 2, y - 2, w + 4, h + 2, GOLD, 1);
        px(x, y, w, h - 2, sel ? c : SLATE, sel ? 1f : 0.6f);
        if (icon != null) sprite(icon, x + 18, y + h / 2 - 1, 26, 26, dim ? 0.5f : 1f);
        text(label, x + (icon != null ? 36 : 8), y + h / 2 + 8, 1.0f, dim ? CREAM.cpy().lerp(SLATE, 0.5f) : CREAM);
        if (right != null) textR(right, x + w - 8, y + h / 2 + 8, 1.0f, GOLD);
    }

    ArrayList<String> statLines(int who, Player p) {
        ArrayList<String> L = new ArrayList<String>(); int i = p.sel[p.tab];
        if (who == 0 && p1Placing) {
            L.add("PLACING " + p1PlaceType.label.toUpperCase()); L.add("Cursor: " + cellLabel(curCol, curRow)); L.add("w / s change the number"); L.add("a / d change the letter");
            L.add("e builds it, q cancels"); L.add("Range circle shows its reach. Red squares are blocked.");
            return L;
        }
        if (p.tab == 0) {
            if (i < 3 && who == 0) {
                TowerType t = TowerType.values()[i]; L.add(t.label); L.add(t.desc); L.add("Range: " + t.range + "   Speed: " + t.interval + "s"); L.add("Damage: " + t.damage + "   Cost: $" + t.cost);
                L.add("Upgrade $" + t.upgradeCost + ": +" + t.rangeUp + " range, +" + t.damageUp + " damage (max 5)");
            } else if (i < 3) {
                EnemyType t = EnemyType.values()[i]; int own = 0; for (int r : roster) if (r == i) own++;
                L.add(t.label); L.add(t.desc); L.add("Health: " + (t.health + t.hpUp * enemyLevel[i]) + "   Speed: " + (t.speed + t.spdUp * enemyLevel[i])); L.add("Barn damage: " + (t.barnDamage + t.dmgUp * enemyLevel[i]) + "   Cost: $" + t.cost);
                L.add("You own: " + own + "   Level: " + enemyLevel[i]); L.add("Upgrade $" + t.upgradeCost + ": +" + t.hpUp + " hp, +" + t.dmgUp + " dmg, +" + t.spdUp + " speed");
            } else if (i < 8) { L.add(rowLabel(who, i) + "  $" + BOOST_COST[i - 3]); L.add((who == 0 ? P1_BOOST_DESC : P2_BOOST_DESC)[i - 3]); }
            else { L.add("READY"); L.add("Locks in everything you bought. The wave starts once both players are ready, or when the timer hits 0. Unconfirmed items are refunded."); }
        } else if (who == 0) {
            ArrayList<Tower> st = sortedTowers();
            if (st.isEmpty()) L.add("No towers yet. Buy one in the Towers tab.");
            else { Tower t = st.get(Math.min(i, st.size() - 1)); L.add(t.type.label + " at " + labelOf(t) + "  (Lv " + t.level + ")"); L.add("Range: " + t.rangeUnits() + (t.maxed() ? "" : " > " + (t.rangeUnits() + t.type.rangeUp)));
                L.add("Damage: " + t.damage() + (t.maxed() ? "" : " > " + (t.damage() + t.type.damageUp))); L.add(t.maxed() ? "MAX LEVEL" : "Upgrade cost: $" + t.type.upgradeCost); L.add("Press e to upgrade."); }
        } else {
            EnemyType t = EnemyType.values()[Math.min(i, 2)]; int lv = enemyLevel[Math.min(i, 2)];
            L.add(t.label + "  (Lv " + lv + ")"); L.add("Health: " + (t.health + t.hpUp * lv) + " > " + (t.health + t.hpUp * (lv + 1))); L.add("Barn dmg: " + (t.barnDamage + t.dmgUp * lv) + " > " + (t.barnDamage + t.dmgUp * (lv + 1)));
            L.add("Speed: " + (t.speed + t.spdUp * lv) + " > " + (t.speed + t.spdUp * (lv + 1))); L.add(lv >= MAX_TOWER_LEVEL ? "MAX LEVEL" : "Upgrade cost: $" + t.upgradeCost); L.add("Applies to every " + t.label + " you own.");
        }
        return L;
    }

    void drawMpPanel(Player p, int who, float x) {
        Color acc = who == 0 ? OLIVE : RED; float rowH = 30;
        px(x, 0, PW, SH, PANEL, 0.97f); px(who == 0 ? x + PW - 3 : x, 0, 3, SH, AMBER, 1);
        text("PLAYER " + (who + 1), x + 14, SH - 10, 1.5f, GOLD);
        String[] tabNames = who == 0 ? new String[]{"Towers", "Upgrades"} : new String[]{"Enemies", "Upgrades"};
        for (int t = 0; t < 2; t++) {
            float tx = x + 10 + t * 114; if (p.tab == t) px(tx - 2, SH - 78, 112, 34, GOLD, 1);
            px(tx, SH - 76, 108, 30, p.tab == t ? acc : SLATE, 1); textC(tabNames[t], tx + 54, SH - 54, 1.0f, CREAM);
        }
        text("$" + p.money, x + 14, SH - 90, 1.7f, GOLD);
        if (p.ready) textR("LOCKED IN", x + PW - 12, SH - 94, 1.0f, OLIVE_HI);
        float top = SH - 120;
        if (p.tab == 0) {
            for (int i = 0; i < 9; i++) {
                float y = top - (i + 1) * rowH - (i >= 3 ? 8 : 0) - (i >= 8 ? 8 : 0); boolean sel = p.sel[0] == i && !p.ready && !(who == 0 && p1Placing);
                TextureRegion icon = i < 3 ? (who == 0 ? towerAnims[i][0].frames[0] : enemyAnim(EnemyType.values()[i]).frames[0]) : null;
                boolean dim = i >= 3 && i < 8 && p.boughtBoost[i - 3];
                String right = i == 8 ? (p.ready ? "OK" : "") : dim ? "OWNED" : "$" + rowCost(who, i);
                if (i >= 3 && i < 8 && i - 3 == 4 && p.security > 0) right = "x" + p.security + " $20";
                drawRow(x + 8, y, PW - 16, rowH, sel, i >= 3 && i < 8 ? AMBER : i == 8 ? OLIVE : acc, rowLabel(who, i), right, icon, dim);
            }
            text("BOOSTERS", x + 14, top - 3 * rowH - 4, 0.7f, AMBER.cpy().lerp(Color.WHITE, 0.3f));
        } else {
            int n = who == 0 ? towers.size() : 3; ArrayList<Tower> st = sortedTowers(); int start = MathUtils.clamp(p.sel[1] - 7, 0, Math.max(0, n - 8));
            for (int r = 0; r < Math.min(8, n); r++) {
                int idx = start + r; float y = top - (r + 1) * rowH; boolean sel = p.sel[1] == idx && !p.ready;
                if (who == 0) { Tower t = st.get(idx); drawRow(x + 8, y, PW - 16, rowH, sel, acc, labelOf(t) + " " + t.type.label + " L" + t.level, t.maxed() ? "MAX" : "$" + t.type.upgradeCost, null, false); }
                else { EnemyType t = EnemyType.values()[idx]; int own = 0; for (int q : roster) if (q == idx) own++;
                    drawRow(x + 8, y, PW - 16, rowH, sel, acc, t.label.replace(" Corn", "") + " L" + enemyLevel[idx] + " x" + own, enemyLevel[idx] >= MAX_TOWER_LEVEL ? "MAX" : "$" + t.upgradeCost, enemyAnim(t).frames[0], false); }
            }
            if (n == 0) text("Nothing to upgrade yet", x + 14, top - 40, 1.0f, CREAM);
        }
        // stats box (shown directly under the list: no click needed)
        float by = 92, bh = 218; px(x + 8, by, PW - 16, bh, DARK, 0.7f); px(x + 8, by + bh - 2, PW - 16, 2, acc, 1);
        ArrayList<String> L = statLines(who, p); float ly = by + bh - 10;
        for (int i = 0; i < L.size() && ly > by + 6; i++) {
            if (i == 0) { text(L.get(i), x + 16, ly, 1.1f, GOLD); ly -= 26; }
            else ly -= wrap(L.get(i), x + 16, ly, PW - 32, 0.85f, CREAM) + 5;
        }
        if (p.toastT > 0) textC(p.toast.length() > 34 ? p.toast.substring(0, 34) + "..." : p.toast, x + PW / 2, 86, 0.8f, new Color(GOLD.r, GOLD.g, GOLD.b, Math.min(1f, p.toastT)));
        String[] caps = who == 0 ? new String[]{"wasd to move", "e to select", "f to switch tabs"} : new String[]{"arrow keys to move", "Enter to select", "/ to switch tabs"};
        for (int i = 0; i < 3; i++) text(caps[i], x + 14, 62 - i * 20, 0.95f, CREAM.cpy().lerp(SLATE, 0.25f));
        if (p.hacked) {
            px(x, 0, PW, SH, DARK, 0.92f); drawStaticPanel(x);
            textC("HACKED!", x + PW / 2, 470, 2.0f, RED_HI); textC("Mash " + (who == 0 ? "E" : "ENTER"), x + PW / 2, 420, 1.3f, CREAM);
            bar(x + 24, 340, PW - 48, 30, p.hackBar); textC("Buy time is ticking...", x + PW / 2, 300, 0.9f, CREAM);
        }
    }

    void drawStaticPanel(float x) {
        for (int i = 0; i < 160; i++) { float g = MathUtils.random(0.3f, 1f); px(x + MathUtils.random(PW), MathUtils.random(SH), MathUtils.random(2f, 8f), 2, tc.set(g, g, g, 1), 0.3f); }
    }
}