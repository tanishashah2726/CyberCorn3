package io.github.tanishashah2726.cybercorn;
// =====================================================================================
//  CYBERCORN - single-file LibGDX tower defense game
//  Art:   needs the "assets" folder (barn, enemies, towers, projectiles, intro sheet) in your LibGDX assets directory.
//  Run:   new Lwjgl3Application(new Cybercorn(), config);   // config.setWindowedMode(1280, 720)
//  Note:  uses the newer InputAdapter.scrolled(float, float) signature (LibGDX 1.9.12+).
//  Add your own "package ...;" line above the imports if your project uses one.
// =====================================================================================

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;

public class Cybercorn extends ApplicationAdapter {

    // ============================== CONSTANTS ==============================
    static final int W = 1280, H = 720, CS = 40, COLS = 26, ROWS = 17;
    static final int MAX_LEVEL = 5, WIN_WAVE = 10, MP_WAVES = 5;          // WIN_WAVE = waves to survive in single player
    static final float RANGE_SCALE = 4f, SPEED_SCALE = 8f, INTRO_FPS = 1f; // range/speed units -> pixels, intro frames per second
    static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    // Palette from the design document
    static final Color SLATE = Color.valueOf("2D3E44"), NAVY = Color.valueOf("1A2552"), OLIVE = Color.valueOf("577011"),
            AMBER = Color.valueOf("B87700"), CRIMSON = Color.valueOf("A61523");
    static final Color GOLD = new Color(1f, .82f, .3f, 1), LIME = new Color(.62f, .8f, .2f, 1), LIGHT = new Color(.86f, .9f, .92f, 1),
            HUD = new Color(.08f, .12f, .14f, .92f), P1_BG = new Color(.102f, .145f, .322f, .94f), P2_BG = new Color(.3f, .05f, .08f, .94f);

    // Tower data (index 0 = Scarecrow, 1 = Microwave, 2 = Farmer)
    static final String[] TN = {"Scarecrow", "Microwave", "Farmer"}, TFILE = {"scarecrow", "microwave", "farmer"};
    static final String[] TD = {"Summons crows to attack", "Shoots balls of fire", "Shoots pitchforks"};
    static final int[] TR = {30, 20, 45}, TRU = {5, 3, 3}, TDM = {10, 15, 5}, TDU = {5, 3, 5}, TC = {30, 40, 60}, TUC = {40, 45, 50};
    static final float[] TS = {0.7f, 1f, 0.3f};
    static final int[] IDLE_N = {2, 2, 2}, CHARGE_N = {9, 6, 3}, SHOOT_N = {5, 9, 2};   // frames per sprite sheet

    // Enemy data (easy, medium, hard)
    static final String[] EN = {"Easy", "Medium", "Hard"};
    static final int[] ROB = {20, 50, 80}, EHP = {40, 75, 150}, EDM = {5, 10, 15}, ESP = {15, 10, 5}, EC = {30, 40, 60},
            EUH = {10, 25, 45}, EUD = {10, 15, 30}, EUC = {40, 45, 50};

    // Booster data (multiplayer)
    static final String[] B1N = {"Sabotage", "Slow Down", "Fire Up", "Hacked", "Security"};
    static final int[] B1C = {50, 50, 60, 40, 20};
    static final String[] B1D = {"Two random enemies go slower\nand do less damage (1 wave)", "Every enemy at half speed\n(1 wave)",
            "Towers shoot twice as fast\n(1 wave)", "Other player must mash their\nselect key (buy time only)", "Sends a hack back at the\nother player"};
    static final String[] B2N = {"Sabotage", "Speed Boost", "Teleportation", "Hacked", "Security"};
    static final int[] B2C = {50, 50, 60, 40, 20};
    static final String[] B2D = {"One random tower is slower and\nweaker (1 wave)", "Every enemy at double speed\n(1 wave)",
            "Enemies spawn at the half way\npoint of the path", "Other player must mash their\nselect key (buy time only)", "Sends a hack back at the\nother player"};

    enum S { MENU, INSTR, INTRO, SP, MP, END }

    // ============================== GAME CLASSES ==============================
    /** A tower the player has placed on the map. */
    static class Tower {
        int type, col, row, level, spent;
        float cooldown, cdTotal = 1f, sinceShot = 99f;
        boolean sabotaged, pending;

        Tower(int type, int col, int row) { this.type = type; this.col = col; this.row = row; this.spent = TC[type]; }
        Tower copy() {
            Tower t = new Tower(type, col, row);
            t.level = level;
            t.spent = spent;
            t.cooldown = cooldown;
            t.cdTotal = cdTotal;
            t.sinceShot = sinceShot;
            t.sabotaged = sabotaged;
            t.pending = false;
            return t;
        }
        float cx() { return col * CS + CS / 2f; }
        float cy() { return row * CS + CS / 2f; }
        float range() { return (TR[type] + TRU[type] * level) * RANGE_SCALE; }
        int damage() { return TDM[type] + TDU[type] * level; }
        boolean canUpgrade() { return level < MAX_LEVEL; }
        int upgradeCost() { return TUC[type]; }
        void upgrade() { level++; spent += TUC[type]; }
        int sellValue() { return spent / 2; }
    }

    /** A cyber-corn walking along the path toward the barn. */
    static class Enemy {
        int type, barnDamage;
        float hp, maxHp, speed, dist, flash;
        boolean sabotaged;

        Enemy(int type, int level) {
            this.type = type;
            maxHp = hp = EHP[type] + EUH[type] * level;
            barnDamage = EDM[type] + EUD[type] * level;
            speed = ESP[type] + 3 * level;
        }
        void move(float dt, float multiplier) { dist += speed * SPEED_SCALE * multiplier * dt; flash = Math.max(0, flash - dt); }
        void takeDamage(float amount) { hp -= amount; flash = .12f; }
        boolean isDead() { return hp <= 0; }
        void sabotage() { sabotaged = true; speed *= .5f; barnDamage = barnDamage / 2; }
    }

    /** A projectile that is only drawn (damage is dealt the moment the tower fires). */
    static class Shot {
        float x1, y1, x2, y2, t, total = .2f; int kind;
        Shot(float x1, float y1, float x2, float y2, int kind) { this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2; this.kind = kind; }
    }

    static class Label {
        String s; float x, y, sc; Color c; boolean center;
        Label(String s, float x, float y, float sc, Color c, boolean center) { this.s = s; this.x = x; this.y = y; this.sc = sc; this.c = c; this.center = center; }
    }

    static class Icon {
        TextureRegion r; float x, y, w, h;
        Icon(TextureRegion r, float x, float y, float w, float h) { this.r = r; this.x = x; this.y = y; this.w = w; this.h = h; }
    }

    // ============================== ENGINE FIELDS ==============================
    S state = S.MENU;
    ShapeRenderer sr; SpriteBatch sb; BitmapFont font; GlyphLayout gl = new GlyphLayout();
    OrthographicCamera cam; FitViewport vp; Random rnd = new Random();
    ArrayList<Label> labels = new ArrayList<>(); ArrayList<Icon> icons = new ArrayList<>(); ArrayList<Texture> textures = new ArrayList<>();
    float mx, my, time, scrollDelta; boolean click, assetsOk;
    String msg = ""; float msgT;

    // art
    TextureRegion barn, fireball, pitchfork; TextureRegion[] crow, introFrames;
    TextureRegion[][] idle = new TextureRegion[3][], charge = new TextureRegion[3][], shoot = new TextureRegion[3][], enemyFrames = new TextureRegion[3][];

    // path
    int[][] WP = {{0, 3}, {5, 3}, {5, 13}, {11, 13}, {11, 5}, {17, 5}, {17, 12}, {22, 12}, {22, 8}, {23, 8}};
    float[] px, py, segLen; float total;
    boolean[][] road = new boolean[32][18], menuWall = new boolean[32][18];
    Color[] fieldShade = new Color[3], roadShade = new Color[3];

    // shared game state
    ArrayList<Tower> towers; ArrayList<Enemy> enemies, spawnQ; ArrayList<Shot> shots; ArrayList<Integer> p2Queue;
    int wave, barnHp, m1, m2, pts1, pts2, kills, reached; float spawnT, enemyMul = 1, buyT, surviveT, barnFlash, introT;
    boolean waveActive, teleport, fireUp, won, isMultiplayer; String endMsg = "";
    // single player
    boolean panelOpen, hacked; int selTool = -1, secLvl; Tower selTower; float hackTimer, hackBar, panelScroll;
    // multiplayer
    int p1Tab, p1Sel, p1Focus, cx, cy, p2Tab, p2Sel; boolean p1Place, hack1, hack2, sec1, sec2, ready1, ready2, sent1, sent2;
    float bar1, bar2; boolean[] b1 = new boolean[5], b2 = new boolean[5]; int[] p2Lvl = new int[3];
    // confirmed snapshots (unconfirmed purchases are rolled back when buy time ends)
    ArrayList<Tower> snapTowers = new ArrayList<>(); ArrayList<Integer> snapQueue = new ArrayList<>();
    int snapM1, snapM2; boolean[] snapB1 = new boolean[5], snapB2 = new boolean[5]; boolean snapSec1, snapSec2; int[] snapLvl = new int[3];

    // ============================== SETUP ==============================
    @Override public void create() {
        cam = new OrthographicCamera(); vp = new FitViewport(W, H, cam); vp.apply(true);
        sr = new ShapeRenderer(); sb = new SpriteBatch(); font = new BitmapFont();
        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override public boolean scrolled(float amountX, float amountY) { scrollDelta += amountY; return true; }
        });
        loadArt(); buildPath();
        for (int i = 0; i < 3; i++) {
            float k = .85f + i * .1f;
            fieldShade[i] = new Color(OLIVE.r * k, OLIVE.g * k, OLIVE.b * k, 1);
            roadShade[i] = new Color(Math.min(1, AMBER.r * (.9f + i * .07f)), Math.min(1, AMBER.g * (.9f + i * .07f)), AMBER.b, 1);
        }
        for (int c = 0; c < 32; c++) for (int r = 0; r < 18; r++) menuWall[c][r] = (c % 4 == 0 && r % 3 != 1) || (r % 4 == 0 && c % 3 != 1);
        reset();
    }

    @Override public void resize(int w, int h) { vp.update(w, h, true); }

    Texture tex(String file) {
        if (!Gdx.files.internal(file).exists()) return null;
        Texture t = new Texture(Gdx.files.internal(file));
        t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        textures.add(t); return t;
    }

    /** Cuts a sprite sheet into frames (left to right, top to bottom). */
    TextureRegion[] frames(String file, int fw, int fh, int count) {
        Texture t = tex(file); TextureRegion[] f = new TextureRegion[count];
        if (t == null) return f;
        int cols = Math.max(1, t.getWidth() / fw);
        for (int i = 0; i < count; i++) f[i] = new TextureRegion(t, (i % cols) * fw, (i / cols) * fh, fw, fh);
        return f;
    }

    void loadArt() {
        assetsOk = Gdx.files.internal("barn.png").exists();
        barn = frames("barn.png", 64, 64, 1)[0];
        String[] en = {"easy.png", "medium.png", "hard.png"};
        for (int i = 0; i < 3; i++) {
            enemyFrames[i] = frames(en[i], 32, 32, 4);
            idle[i] = frames(TFILE[i] + "_idle.png", 48, 48, IDLE_N[i]);
            charge[i] = frames(TFILE[i] + "_charging.png", 48, 48, CHARGE_N[i]);
            shoot[i] = frames(TFILE[i] + "_shooting.png", 48, 48, SHOOT_N[i]);
        }
        crow = frames("crow.png", 12, 12, 2); fireball = frames("fireball.png", 12, 12, 1)[0]; pitchfork = frames("pitchfork.png", 12, 12, 1)[0];
        introFrames = frames("intro.png", 500, 250, 15);
    }

    void buildPath() {
        int n = WP.length; px = new float[n]; py = new float[n]; segLen = new float[n - 1];
        for (int i = 0; i < n; i++) { px[i] = WP[i][0] * CS + CS / 2f; py[i] = WP[i][1] * CS + CS / 2f; }
        for (int i = 0; i < n - 1; i++) {
            segLen[i] = Math.abs(px[i + 1] - px[i]) + Math.abs(py[i + 1] - py[i]); total += segLen[i];
            for (int c = Math.min(WP[i][0], WP[i + 1][0]); c <= Math.max(WP[i][0], WP[i + 1][0]); c++)
                for (int r = Math.min(WP[i][1], WP[i + 1][1]); r <= Math.max(WP[i][1], WP[i + 1][1]); r++) road[c][r] = true;
        }
    }

    /** Puts every game value back to its starting state (wave 1, $50, barn 100). */
    void reset() {
        towers = new ArrayList<>(); enemies = new ArrayList<>(); spawnQ = new ArrayList<>(); shots = new ArrayList<>(); p2Queue = new ArrayList<>();
        waveActive = false; enemyMul = 1; teleport = fireUp = hacked = won = false; selTool = -1; selTower = null; secLvl = 0; panelScroll = 0;
        p2Lvl = new int[3]; pts1 = pts2 = kills = reached = 0; hack1 = hack2 = sec1 = sec2 = ready1 = ready2 = sent1 = sent2 = false; p1Place = false;
        b1 = new boolean[5]; b2 = new boolean[5]; p1Tab = p2Tab = p1Sel = p2Sel = p1Focus = 0; cx = cy = 0;
        wave = 1; barnHp = 100; m1 = m2 = 50; panelOpen = true; msg = ""; msgT = 0; buyT = 60;
    }

    // ============================== MAIN LOOP ==============================
    @Override public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.05f); time += dt;
        Vector3 v = vp.unproject(new Vector3(Gdx.input.getX(), Gdx.input.getY(), 0)); mx = v.x; my = v.y;
        click = Gdx.input.isButtonJustPressed(Buttons.LEFT);
        labels.clear(); icons.clear(); msgT = Math.max(0, msgT - dt); barnFlash = Math.max(0, barnFlash - dt);

        update(dt);

        ScreenUtils.clear(0, 0, 0, 1);
        vp.apply(); sr.setProjectionMatrix(cam.combined); sb.setProjectionMatrix(cam.combined);
        Gdx.gl.glEnable(GL20.GL_BLEND); Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        sr.begin(ShapeRenderer.ShapeType.Filled); drawGround(); sr.end();           // layer 1: ground
        sb.begin(); drawSprites(); sb.setColor(Color.WHITE); sb.end();               // layer 2: pixel-art sprites
        sr.begin(ShapeRenderer.ShapeType.Filled); drawUI(); sr.end();                // layer 3: bars, panels, buttons
        sb.begin();                                                                  // layer 4: UI icons and text
        for (Icon i : icons) if (i.r != null) sb.draw(i.r, i.x, i.y, i.w, i.h);
        for (Label t : labels) {
            font.setColor(t.c); font.getData().setScale(t.sc);
            if (t.center) { gl.setText(font, t.s); font.draw(sb, t.s, t.x - gl.width / 2f, t.y); } else font.draw(sb, t.s, t.x, t.y);
        }
        sb.end(); font.getData().setScale(1); scrollDelta = 0;
    }

    void update(float dt) {
        switch (state) {
            case INTRO: updateIntro(dt); break;
            case SP: updateSP(dt); break;
            case MP: updateMP(dt); break;
            default: break;
        }
    }

    void drawGround() {
        switch (state) {
            case MENU: case INSTR: drawMenuField(); break;
            case INTRO: rc(0, 0, W, H, Color.BLACK); break;
            case SP: case MP: drawField(); break;
            default: rc(0, 0, W, H, new Color(.06f, .08f, .11f, 1));
        }
    }

    void drawSprites() {
        switch (state) {
            case MENU: {   // mascots marching next to the title
                for (int i = 0; i < 3; i++) spr(enemyFrames[i][(int) (time * 6) % 4], 70 + i * 100, 80, 110, 110);
                spr(barn, 1000, 70, 200, 200); break;
            }
            case INTRO: {
                int f = Math.min(introFrames.length - 1, (int) (introT * INTRO_FPS));
                spr(introFrames[f], 0, 40, W, 640); break;
            }
            case SP: case MP: drawWorldSprites(); break;
            default: break;
        }
    }

    void drawUI() {
        switch (state) {
            case MENU: drawMenuUI(); break;
            case INSTR: drawInstrUI(); break;
            case INTRO: txt("Click or press SPACE to skip", W / 2f, 28, 1.1f, LIGHT, true); break;
            case SP: drawSPUI(); break;
            case MP: drawMPUI(); break;
            case END: drawEndUI(); break;
        }
    }

    // ============================== HELPERS ==============================
    void rc(float x, float y, float w, float h, Color c) { sr.setColor(c); sr.rect(x, y, w, h); }
    void outline(float x, float y, float w, float h, float t, Color c) { rc(x, y, w, t, c); rc(x, y + h - t, w, t, c); rc(x, y, t, h, c); rc(x + w - t, y, t, h, c); }
    void spr(TextureRegion r, float x, float y, float w, float h) { if (r != null) sb.draw(r, x, y, w, h); }
    void uspr(TextureRegion r, float x, float y, float w, float h) { icons.add(new Icon(r, x, y, w, h)); }
    void txt(String s, float x, float y, float sc, Color c, boolean center) { labels.add(new Label(s, x, y, sc, c, center)); }
    void txt(String s, float x, float y) { txt(s, x, y, 1f, Color.WHITE, false); }
    void say(String s) { msg = s; msgT = 3f; }
    boolean hit(float x, float y, float bx, float by, float bw, float bh) { return x >= bx && x <= bx + bw && y >= by && y <= by + bh; }
    boolean kp(int k) { return Gdx.input.isKeyJustPressed(k); }
    Color shade(Color c, float k, float a) { return new Color(c.r * k, c.g * k, c.b * k, a); }

    /** Immediate-mode button: draws itself and returns true on the frame it is clicked. */
    boolean btn(String s, float x, float y, float w, float h, boolean enabled) {
        boolean hv = hit(mx, my, x, y, w, h);
        rc(x - 3, y - 3, w + 6, h + 6, NAVY);
        rc(x, y, w, h, !enabled ? SLATE : hv ? new Color(AMBER).lerp(Color.WHITE, .3f) : AMBER);
        txt(s, x + w / 2, y + h / 2 + 9, 1.2f, enabled ? NAVY : LIGHT, true);
        if (enabled && hv && click) { click = false; return true; }
        return false;
    }

    void bar(float x, float y, float w, float h, float frac, Color fill) {
        rc(x, y, w, h, shade(CRIMSON, .7f, 1)); rc(x, y, w * Math.max(0, Math.min(1, frac)), h, fill);
    }

    /** Position (x, y) on the path after walking distance d. */
    float[] pos(float d) {
        for (int i = 0; i < segLen.length; i++) {
            if (d <= segLen[i] || i == segLen.length - 1) {
                float t = Math.min(1, d / segLen[i]);
                return new float[]{px[i] + (px[i + 1] - px[i]) * t, py[i] + (py[i + 1] - py[i]) * t};
            }
            d -= segLen[i];
        }
        return new float[]{px[0], py[0]};
    }

    boolean barnCell(int c, int r) { return c >= 24 && c <= 25 && r >= 6 && r <= 10; }
    Tower towerAt(int c, int r) { for (Tower t : towers) if (t.col == c && t.row == r) return t; return null; }
    boolean valid(int c, int r) { return c >= 0 && c < COLS && r >= 0 && r < ROWS && !road[c][r] && !barnCell(c, r) && towerAt(c, r) == null; }

    // String helpers (grid coordinates look like "C7": a letter for the column, a number for the row)
    String cellLabel(int c, int r) { return ALPHABET.substring(c, c + 1) + (r + 1); }
    int parseColumn(String label) { return ALPHABET.indexOf(label.substring(0, 1)); }
    int parseRow(String label) { return Integer.parseInt(label.substring(1)) - 1; }

    String towerInfo(int t, int lvl) {
        return TN[t] + ": " + TD[t] + "\nRange " + (TR[t] + TRU[t] * lvl) + "   Speed " + TS[t] + "s\nDamage " + (TDM[t] + TDU[t] * lvl)
                + "   Cost $" + TC[t] + "\nUpgrade: +" + TRU[t] + " range, +" + TDU[t] + " dmg\nUpgrade cost $" + TUC[t];
    }
    String enemyInfo(int t, int lvl) {
        return EN[t] + " corn (" + ROB[t] + "% robot)\nHealth " + (EHP[t] + EUH[t] * lvl) + "   Barn damage " + (EDM[t] + EUD[t] * lvl)
                + "\nSpeed " + (ESP[t] + 3 * lvl) + "   Cost $" + EC[t] + "\nUpgrade: +" + EUH[t] + " hp, +" + EUD[t] + " dmg, +3 spd\nUpgrade cost $" + EUC[t] + "  (level " + lvl + "/5)";
    }

    // ============================== FIELD / WORLD DRAWING ==============================
    void drawMenuField() {
        rc(0, 0, W, H, shade(AMBER, 1.0f, 1));
        for (int c = 0; c < 32; c++) for (int r = 0; r < 18; r++)
            if (menuWall[c][r]) rc(c * CS, r * CS, CS, CS, fieldShade[(c + r) % 3]);
    }

    void drawField() {
        rc(0, 0, W, H, OLIVE);
        for (int c = 0; c < 32; c++) for (int r = 0; r < 17; r++) {
            int k = (c * 7 + r * 13) % 3;
            if (road[c][r]) rc(c * CS, r * CS, CS, CS, roadShade[k]); else rc(c * CS + 1, r * CS + 1, CS - 2, CS - 2, fieldShade[k]);
        }
    }

    /** Picks the animation frame for a tower: shooting, then charging while reloading, then idle. */
    TextureRegion towerFrame(Tower t) {
        float p = t.sinceShot / t.cdTotal;
        if (p < 1f) {
            if (p < .4f) return pick(shoot[t.type], p / .4f);
            return pick(charge[t.type], (p - .4f) / .6f);
        }
        return idle[t.type][((int) (time * 2.5f) + t.col) % idle[t.type].length];
    }
    TextureRegion pick(TextureRegion[] a, float frac) { return a[Math.min(a.length - 1, (int) (frac * a.length))]; }

    void drawWorldSprites() {
        if (barnFlash > 0) sb.setColor(1f, .45f, .45f, 1);
        spr(barn, 956, 298, 84, 84); sb.setColor(Color.WHITE);
        for (int r = ROWS - 1; r >= 0; r--)                      // draw back rows first so towers overlap nicely
            for (Tower t : towers) if (t.row == r) {
                if (t.pending) sb.setColor(1, 1, 1, .55f); else if (hacked || t.sabotaged) sb.setColor(.6f, .8f, 1f, 1);
                spr(towerFrame(t), t.cx() - 24, t.row * CS - 4, 48, 48); sb.setColor(Color.WHITE);
            }
        for (Enemy e : enemies) {
            float[] p = pos(e.dist);
            if (e.flash > 0) sb.setColor(1f, .5f, .5f, 1); else if (e.sabotaged) sb.setColor(.6f, .75f, 1f, 1);
            spr(enemyFrames[e.type][(int) (time * 8) % 4], p[0] - 20, p[1] - 18, 40, 40); sb.setColor(Color.WHITE);
        }
        for (Shot s : shots) {
            float f = s.t / s.total, x = s.x1 + (s.x2 - s.x1) * f, y = s.y1 + (s.y2 - s.y1) * f;
            float ang = (float) Math.toDegrees(Math.atan2(s.y2 - s.y1, s.x2 - s.x1));
            if (s.kind == 0) spr(crow[(int) (time * 10) % 2], x - 12, y - 12, 24, 24);
            else { TextureRegion pr = s.kind == 1 ? fireball : pitchfork; if (pr != null) sb.draw(pr, x - 12, y - 12, 12, 12, 24, 24, 1, 1, ang); }
        }
    }

    /** Bars, ranges and the security-camera frame drawn on top of the sprites. */
    void drawWorldOverlay() {
        for (Enemy e : enemies) { float[] p = pos(e.dist); bar(p[0] - 13, p[1] + 24, 26, 4, e.hp / e.maxHp, LIME); }
        bar(956, 284, 84, 10, barnHp / 100f, LIME);
        txt("BARN " + barnHp, 998, 282, 1f, Color.WHITE, true);
        if (selTower != null && state == S.SP) { sr.setColor(1, 1, 1, .15f); sr.circle(selTower.cx(), selTower.cy(), selTower.range()); outline(selTower.col * CS, selTower.row * CS, CS, CS, 2, GOLD); }
        for (Tower t : towers) { for (int i = 0; i < t.level; i++) rc(t.col * CS + 3 + i * 7, t.row * CS - 2, 5, 5, GOLD); if (t.sabotaged) rc(t.col * CS + 4, t.row * CS + 40, 32, 4, CRIMSON); }
        for (int y = 0; y < 680; y += 6) rc(0, y, W, 1, new Color(0, 0, 0, .12f));        // scanlines
    }

    /** White corner brackets like the security-camera frame in the intro scene. */
    void cornerBrackets() {
        Color wc = new Color(1, 1, 1, .8f); int m = 8, len = 36, th = 4;
        rc(m, H - m - th, len, th, wc); rc(m, H - m - len, th, len, wc); rc(W - m - len, H - m - th, len, th, wc); rc(W - m - th, H - m - len, th, len, wc);
        rc(m, m, len, th, wc); rc(m, m, th, len, wc); rc(W - m - len, m, len, th, wc); rc(W - m - th, m, th, len, wc);
    }

    void drawMessage() {
        if (msgT > 0) { float cxm = state == S.SP ? 520 : 640; rc(cxm - 260, 24, 520, 28, HUD); txt(msg, cxm, 46, 1.1f, GOLD, true); }
    }

    void ghost(int type, int c, int r, boolean ok) {
        if (c < 0 || c >= COLS || r < 0 || r >= ROWS) return;
        rc(c * CS, r * CS, CS, CS, ok ? new Color(.6f, 1f, .2f, .45f) : new Color(CRIMSON.r, CRIMSON.g, CRIMSON.b, .6f));
        sr.setColor(1, 1, 1, .15f); sr.circle(c * CS + 20, r * CS + 20, TR[type] * RANGE_SCALE);
    }

    // ============================== MENU / INSTRUCTIONS / END ==============================
    void drawMenuUI() {
        rc(360, 110, 560, 540, new Color(NAVY.r, NAVY.g, NAVY.b, .88f)); outline(360, 110, 560, 540, 4, AMBER);
        txt("CYBERCORN", W / 2f, 615, 4.2f, new Color(AMBER).lerp(Color.WHITE, .35f), true);
        txt("Revenge of the Popcorn", W / 2f, 545, 1.5f, Color.WHITE, true);
        if (btn("Single Player", 490, 440, 300, 55, true)) { reset(); state = S.INTRO; introT = 0; }
        if (btn("Multiplayer", 490, 370, 300, 55, true)) { reset(); state = S.MP; startBuy(); }
        if (btn("Instructions", 490, 300, 300, 55, true)) state = S.INSTR;
        if (!assetsOk) txt("ART NOT FOUND - copy the assets folder\ninto your LibGDX assets directory", W / 2f, 230, 1.1f, GOLD, true);
    }

    void drawInstrUI() {
        rc(20, 50, 1240, 650, new Color(NAVY.r, NAVY.g, NAVY.b, .93f)); outline(20, 50, 1240, 650, 4, AMBER);
        txt("HOW TO PLAY", W / 2f, 690, 2.4f, new Color(AMBER).lerp(Color.WHITE, .35f), true);
        String s = "Old Farmer Hank turned your cousins into popcorn. Now the corn is back - half corn, half ROBOT - and it wants revenge on his barn!\n\n"
                + "SINGLE PLAYER (mouse)\n"
                + "- You start on wave 1 with $50. The barn has 100 health. Pick a tower in the right panel (scroll the wheel to see them all), then click the map.\n"
                + "- Click a placed tower to see its stats on the left: upgrade it (5 upgrades max) or sell it. Press PLAY (top right) to start the next wave.\n"
                + "- Enemies that reach the barn hurt it: -5 easy, -10 medium, -15 hard. After each wave you earn $40 plus $5 for every enemy you destroyed.\n"
                + "- Enemies upgrade automatically every 5 waves. Survive " + WIN_WAVE + " waves to win - if the barn hits 0 you lose.\n"
                + "- HACKS! Every 15 seconds during a wave the cyber-corn hacks you: towers fire at half speed and damage, enemies run twice as fast and the screen fills\n"
                + "  with static. Mash the mouse or SPACE to fill the bar before it drains! Buy SECURITY ($20) in the side panel to add 5 seconds between hacks.\n\n"
                + "MULTIPLAYER (two players, one keyboard, 5 waves, 60 second buy phase before each wave)\n"
                + "- Both players start with $50. Player 1 (Farmer, left) uses W A S D to move, E to select and F to switch the Towers / Upgrades tabs.\n"
                + "  After picking a tower: W/S change the column letter or row number, A/D move between letter, number, CONFIRM and CANCEL, E presses.\n"
                + "- Player 2 (Cybercorn, right) uses the ARROW keys, ENTER to select and / to switch the Enemies / Upgrades tabs. Enemies come out in the order bought.\n"
                + "- Choose CONFIRM / READY when you are done. Anything not confirmed when the timer ends is cancelled and refunded. Boosters last one wave.\n"
                + "- Points: Player 1 gets 1 point per hit and 5 per kill. Player 2 gets 1 point per 5 seconds an enemy survives and 10 when one reaches the barn.\n"
                + "  Most points after wave 5 wins - and if the barn reaches 0 health, Player 2 wins instantly. Each wave pays $40 (+$5 per kill / per enemy that reaches the barn).\n"
                + "- HACKED booster: the victim must mash their select key to fill a bar. SECURITY bounces a hack back; if both players have it, nobody is hacked.";
        txt(s, 40, 650, 1.0f, Color.WHITE, false);
        if (btn("Back", 40, 62, 140, 40, true) || kp(Keys.ESCAPE)) state = S.MENU;
    }

    void endGame() {
        state = S.END;
        if (!isMultiplayer) {
            won = barnHp > 0;
            endMsg = won ? "You protected the barn through " + WIN_WAVE + " waves!" : "The cyber-corn destroyed your barn on wave " + wave + ".";
        } else if (barnHp <= 0) { endMsg = "The barn was destroyed - Player 2 (Cybercorn) wins!\nP1 " + pts1 + " pts   P2 " + pts2 + " pts"; won = false; }
        else {
            String winner = pts1 > pts2 ? "Player 1 (Farmer) wins!" : pts2 > pts1 ? "Player 2 (Cybercorn) wins!" : "It's a tie!";
            endMsg = winner + "\nP1 " + pts1 + " pts   P2 " + pts2 + " pts"; won = true;
        }
    }

    void drawEndUI() {
        rc(300, 200, 680, 380, new Color(NAVY.r, NAVY.g, NAVY.b, .95f)); outline(300, 200, 680, 380, 4, won ? LIME : CRIMSON);
        txt(isMultiplayer ? "FINAL RESULT" : won ? "YOU WIN!" : "GAME OVER", W / 2f, 540, 3.4f, won ? LIME : new Color(CRIMSON).lerp(Color.WHITE, .25f), true);
        txt(endMsg, W / 2f, 450, 1.5f, Color.WHITE, true);
        if (btn("Main Menu", 490, 235, 300, 55, true)) state = S.MENU;
    }

    void updateIntro(float dt) {
        introT += dt;
        boolean finished = introT * INTRO_FPS >= introFrames.length + 1.5f;
        if (finished || click || kp(Keys.SPACE) || kp(Keys.ENTER) || kp(Keys.ESCAPE)) { state = S.SP; isMultiplayer = false; say("Pick a tower, place it, then press PLAY!"); click = false; }
    }

    // ============================== SHARED WAVE SIMULATION ==============================
    void updateWave(float dt) {
        boolean mp = isMultiplayer; float tm = hacked ? 2f : 1f;
        spawnT -= dt;
        if (!spawnQ.isEmpty() && spawnT <= 0) { Enemy e = spawnQ.remove(0); e.dist = teleport ? total / 2 : 0; enemies.add(e); spawnT = 0.8f; }
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i); e.move(dt, enemyMul * tm);
            if (e.dist >= total) {                                   // enemy reached the barn
                barnHp -= e.barnDamage; barnFlash = .3f; reached++; if (mp) pts2 += 10;
                enemies.remove(i);
            }
        }
        for (Tower t : towers) {                                      // nested loops: every tower looks at every enemy
            t.sinceShot += dt; t.cooldown -= dt;
            if (t.cooldown > 0) continue;
            Enemy target = null;
            for (Enemy e : enemies) {
                float[] p = pos(e.dist);
                if (Math.hypot(p[0] - t.cx(), p[1] - t.cy()) <= t.range() && (target == null || e.dist > target.dist)) target = e;
            }
            if (target != null) fire(t, target);
        }
        for (int i = shots.size() - 1; i >= 0; i--) { Shot s = shots.get(i); s.t += dt; if (s.t >= s.total) shots.remove(i); }
        if (mp && !enemies.isEmpty()) { surviveT += dt; if (surviveT >= 5f) { surviveT -= 5f; pts2++; } }   // P2: 1 point per 5s enemies survive
        if (barnHp <= 0) { barnHp = 0; endGame(); return; }
        if (waveActive && spawnQ.isEmpty() && enemies.isEmpty()) endWave();
    }

    void fire(Tower t, Enemy e) {
        float dmg = t.damage() * (hacked ? .5f : 1f) * (t.sabotaged ? .5f : 1f);
        e.takeDamage(dmg);
        if (isMultiplayer) pts1++;                                    // P1: 1 point per hit
        float[] p = pos(e.dist); shots.add(new Shot(t.cx(), t.cy(), p[0], p[1], t.type));
        float cd = TS[t.type] * (fireUp ? .5f : 1f) * (hacked ? 2f : 1f) * (t.sabotaged ? 2f : 1f);
        t.cooldown = cd; t.cdTotal = cd; t.sinceShot = 0;
        if (e.isDead()) { enemies.remove(e); kills++; if (isMultiplayer) pts1 += 5; }
    }

    void endWave() {
        waveActive = false; shots.clear(); enemyMul = 1; teleport = fireUp = false; surviveT = 0;
        for (Tower t : towers) t.sabotaged = false;
        b1 = new boolean[5]; b2 = new boolean[5]; sec1 = sec2 = sent1 = sent2 = false;
        int reward1 = 40 + 5 * kills, reward2 = 40 + 5 * reached;
        m1 += reward1; kills = 0; reached = 0; wave++;
        if (isMultiplayer) {
            m2 += reward2;
            if (wave > MP_WAVES) { endGame(); return; }
            startBuy(); say("Wave cleared! P1 +$" + reward1 + "  P2 +$" + reward2);
        } else {
            hacked = false; hackTimer = 0;
            if (wave > WIN_WAVE) { endGame(); return; }
            say("Wave cleared! +$" + reward1);
        }
    }

    // ============================== SINGLE PLAYER ==============================
    float panelX() { return panelOpen ? 1040 : 1280; }
    boolean overUI() { return my >= 680 || (panelOpen && mx >= 1040) || hit(mx, my, panelX() - 24, 340, 24, 60) || (selTower != null && hit(mx, my, 10, 100, 280, 330)); }

    void startWaveSP() {
        spawnQ.clear(); int lvl = (wave - 1) / 5;
        ArrayList<Integer> types = new ArrayList<>();
        int easy = 3 + wave * 2, medium = Math.max(0, wave - 2), hard = Math.max(0, wave - 5), made = 0;
        while (made < easy) { types.add(0); made++; }
        for (int i = 0; i < medium; i++) types.add(1);
        for (int i = 0; i < hard; i++) types.add(2);
        Collections.shuffle(types, rnd);
        for (int t : types) spawnQ.add(new Enemy(t, lvl));
        waveActive = true; hackTimer = 0; hacked = false; selTool = -1; spawnT = 0; kills = 0; reached = 0;
        say("Wave " + wave + " incoming: " + spawnQ.size() + " enemies!");
    }

    void updateSP(float dt) {
        isMultiplayer = false;
        if (kp(Keys.ESCAPE)) { state = S.MENU; return; }
        if (panelOpen && mx >= 1040 && my < 640) panelScroll = Math.max(0, Math.min(40, panelScroll + scrollDelta * 30f));
        if (!waveActive) return;
        if (hacked) {                                                // hack minigame: fill the bar before it drains
            if (click || kp(Keys.SPACE)) hackBar += 10;
            click = false; hackBar = Math.max(0, hackBar - 30 * dt);
            if (hackBar >= 100) { hacked = false; hackTimer = 0; say("Hack stopped!"); }
        } else {
            hackTimer += dt;
            if (hackTimer >= 15 + 5 * secLvl) { hacked = true; hackBar = 40; }
        }
        updateWave(dt);
    }

    void drawSPUI() {
        drawWorldOverlay();
        int hc = (int) (mx / CS), hr = (int) (my / CS);
        if (selTool >= 0 && !overUI()) ghost(selTool, hc, hr, valid(hc, hr) && m1 >= TC[selTool]);
        // top bar
        rc(0, 680, W, 40, HUD); cornerBrackets(); drawMessage();
        if ((int) (time * 2) % 2 == 0) { sr.setColor(1, 0, 0, 1); sr.circle(26, 700, 7); }
        txt("REC", 40, 708, 1.3f, new Color(1f, .3f, .3f, 1), false);
        txt("WAVE " + wave + "/" + WIN_WAVE, 110, 710, 1.4f, Color.WHITE, false);
        txt("$" + m1, 290, 710, 1.4f, GOLD, false);
        if (hacked) txt("!! HACKED !!", 520, 710, 1.4f, new Color(1f, .35f, .35f, 1), false);
        if (btn(waveActive ? "..." : "PLAY >", 1170, 684, 100, 32, !waveActive)) startWaveSP();
        // right panel with scrollable cards
        if (panelOpen) {
            rc(1040, 0, 240, 680, new Color(SLATE.r, SLATE.g, SLATE.b, .95f));
            for (int i = 0; i < 4; i++) {
                float y = 640 - (i + 1) * 170 + panelScroll;
                if (y < 0 || y + 164 > 640) continue;                  // only draw cards fully inside the panel
                boolean hv = hit(mx, my, 1048, y, 224, 164);
                rc(1048, y, 224, 164, selTool == i ? OLIVE : hv ? new Color(NAVY).lerp(Color.WHITE, .12f) : NAVY);
                if (i < 3) {
                    uspr(idle[i][0], 1052, y + 96, 64, 64);
                    txt(TN[i], 1124, y + 154, 1.2f, Color.WHITE, false); txt("$" + TC[i], 1124, y + 130, 1.3f, GOLD, false);
                    txt(TD[i] + "\nRange " + TR[i] + "   Speed " + TS[i] + "s   Dmg " + TDM[i] + "\nUpgrade: +" + TRU[i] + " rng, +" + TDU[i] + " dmg\nUpgrade cost $" + TUC[i], 1056, y + 88, .88f, LIGHT, false);
                    if (hv && click) { click = false; if (m1 >= TC[i]) { selTool = i; selTower = null; } else say("Not enough money for a " + TN[i] + "!"); }
                } else {
                    rc(1074, y + 100, 22, 26, AMBER); outline(1076, y + 118, 18, 30, 4, LIGHT); rc(1081, y + 108, 8, 10, NAVY);   // padlock icon
                    txt("SECURITY", 1124, y + 154, 1.2f, Color.WHITE, false); txt("$20", 1124, y + 130, 1.3f, GOLD, false);
                    txt("Stops hacks: +5 seconds\nbetween each hack.\nHack every " + (15 + 5 * secLvl) + "s now.\nBought: " + secLvl + " time(s)", 1056, y + 88, .88f, LIGHT, false);
                    if (hv && click) { click = false; if (m1 >= 20) { m1 -= 20; secLvl++; say("Security bought! Hacks are now every " + (15 + 5 * secLvl) + "s"); } else say("Not enough money for Security!"); }
                }
            }
            rc(1040, 640, 240, 40, NAVY); txt("TOWERS", 1160, 670, 1.4f, new Color(AMBER).lerp(Color.WHITE, .3f), true);
            txt("mouse wheel = scroll", 1160, 22, .85f, LIGHT, true);
        }
        if (btn(panelOpen ? ">" : "<", panelX() - 24, 340, 24, 60, true)) panelOpen = !panelOpen;
        // tower stats menu on the left
        if (selTower != null) {
            Tower t = selTower; rc(10, 100, 280, 330, new Color(NAVY.r, NAVY.g, NAVY.b, .95f)); outline(10, 100, 280, 330, 3, AMBER);
            uspr(idle[t.type][0], 20, 354, 64, 64);
            txt(TN[t.type], 96, 414, 1.4f, new Color(AMBER).lerp(Color.WHITE, .3f), false); txt("Level " + t.level + "/" + MAX_LEVEL, 96, 388, 1.1f, Color.WHITE, false);
            txt(TD[t.type] + "\nRange " + (TR[t.type] + TRU[t.type] * t.level) + "\nSpeed " + TS[t.type] + "s per shot\nDamage " + t.damage(), 20, 338, 1.05f, Color.WHITE, false);
            txt(t.canUpgrade() ? "Next upgrade: Range +" + TRU[t.type] + ", Dmg +" + TDU[t.type] + "\nUpgrade cost $" + t.upgradeCost() : "MAX LEVEL", 20, 246, 1.05f, GOLD, false);
            txt("Sell value $" + t.sellValue(), 20, 190, 1.05f, Color.WHITE, false);
            if (btn("Upgrade", 20, 110, 120, 40, t.canUpgrade())) {
                if (m1 >= t.upgradeCost()) { m1 -= t.upgradeCost(); t.upgrade(); say(TN[t.type] + " upgraded to level " + t.level); } else say("Not enough money to upgrade!");
            }
            if (btn("Sell", 150, 110, 130, 40, true)) { m1 += t.sellValue(); towers.remove(t); selTower = null; say("Sold for $" + t.sellValue()); }
        }
        // hack overlay: static + minigame bar
        if (hacked) {
            for (int i = 0; i < 400; i++) rc((float) (Math.random() * W), (float) (Math.random() * 680), 2 + (float) (Math.random() * 30), 2, new Color(1, 1, 1, .25f + (float) Math.random() * .3f));
            rc(390, 300, 500, 90, new Color(0, 0, 0, .85f)); outline(390, 300, 500, 90, 3, CRIMSON);
            txt("HACKED!  Click / SPACE to fill the bar!", W / 2f, 380, 1.4f, new Color(1f, .4f, .4f, 1), true);
            bar(410, 315, 460, 30, hackBar / 100f, LIME);
        }
        // map click: place a tower or select one
        if (click && !overUI()) {
            if (selTool >= 0) {
                if (m1 < TC[selTool]) say("Not enough money!");
                else if (!valid(hc, hr)) say("You can't build on " + cellLabel(Math.max(0, Math.min(COLS - 1, hc)), Math.max(0, Math.min(ROWS - 1, hr))) + "!");
                else { towers.add(new Tower(selTool, hc, hr)); m1 -= TC[selTool]; if (m1 < TC[selTool]) selTool = -1; }
            } else selTower = towerAt(hc, hr);
        }
        if (Gdx.input.isButtonJustPressed(Buttons.RIGHT)) selTool = -1;
    }

    // ============================== MULTIPLAYER ==============================
    void startBuy() {
        buyT = 60; ready1 = ready2 = false; p1Place = false; p1Tab = p2Tab = p1Sel = p2Sel = 0;
        commit1(); commit2();
    }

    // Snapshots store what each player has CONFIRMED; anything else is undone when the buy timer runs out
    void commit1() { snapM1 = m1; snapTowers = new ArrayList<>(); for (Tower t : towers) snapTowers.add(t.copy()); snapB1 = b1.clone(); snapSec1 = sec1; for (Tower t : towers) t.pending = false; }
    void rollback1() { m1 = snapM1; towers = new ArrayList<>(); for (Tower t : snapTowers) towers.add(t.copy()); b1 = snapB1.clone(); sec1 = snapSec1; }
    void commit2() { snapM2 = m2; snapQueue = new ArrayList<>(p2Queue); snapLvl = p2Lvl.clone(); snapB2 = b2.clone(); snapSec2 = sec2; }
    void rollback2() { m2 = snapM2; p2Queue = new ArrayList<>(snapQueue); p2Lvl = snapLvl.clone(); b2 = snapB2.clone(); sec2 = snapSec2; }

    /** Hack: the victim must mash a key. Security bounces it back; two Securities cancel it. */
    void hack(int target) {
        boolean targetSec = target == 1 ? sec1 : sec2, otherSec = target == 1 ? sec2 : sec1; int victim = target;
        if (targetSec) { if (otherSec) { say("Both players have Security - no hack!"); return; } victim = 3 - target; }
        if (victim == 1) { hack1 = true; bar1 = 0; } else { hack2 = true; bar2 = 0; }
        say("Player " + victim + " got HACKED!");
    }

    void useBooster(int player, int b) {                           // booster purchases are handled by name
        String name = player == 1 ? B1N[b] : B2N[b];
        if (name.equals("Security")) { if (player == 1) sec1 = true; else sec2 = true; }
        // Hacked is sent when the buyer confirms (see toggleReady); other boosters are applied when the wave starts
    }

    void toggleReady(int player) {
        if (player == 1) {
            ready1 = !ready1;
            if (ready1) { commit1(); if (b1[3] && !sent1) { sent1 = true; hack(2); } }
        } else {
            ready2 = !ready2;
            if (ready2) { commit2(); if (b2[3] && !sent2) { sent2 = true; hack(1); } }
        }
    }

    void startWaveMP() {
        if (!ready1) rollback1();                                  // unconfirmed purchases do not count
        if (!ready2) rollback2();
        spawnQ.clear();
        for (int t : p2Queue) spawnQ.add(new Enemy(t, p2Lvl[t]));
        p2Queue.clear();
        if (b1[0]) {                                               // Sabotage: two random enemies
            int marked = 0, guard = 0;
            while (marked < 2 && marked < spawnQ.size() && guard < 200) {
                Enemy e = spawnQ.get((int) (Math.random() * spawnQ.size()));
                if (!e.sabotaged) { e.sabotage(); marked++; }
                guard++;
            }
        }
        if (b2[0] && !towers.isEmpty()) towers.get((int) (Math.random() * towers.size())).sabotaged = true;
        enemyMul = 1; if (b1[1]) enemyMul *= .5f; if (b2[1]) enemyMul *= 2f;
        teleport = b2[2]; fireUp = b1[2]; hack1 = hack2 = false; p1Place = false; waveActive = true; spawnT = 0; surviveT = 0; kills = 0; reached = 0;
    }

    void updateMP(float dt) {
        isMultiplayer = true;
        if (kp(Keys.ESCAPE)) { state = S.MENU; return; }
        if (waveActive) { updateWave(dt); return; }
        buyT -= dt;
        if (hack1) { bar1 = Math.max(0, bar1 - 8 * dt); if (bar1 >= 100) hack1 = false; }
        if (hack2) { bar2 = Math.max(0, bar2 - 8 * dt); if (bar2 >= 100) hack2 = false; }
        p1Input(); p2Input();
        if (hack1 && bar1 >= 100) hack1 = false;
        if (hack2 && bar2 >= 100) hack2 = false;
        if (buyT <= 0 || (ready1 && ready2)) startWaveMP();
    }

    void tryPlaceP1() {
        String label = cellLabel(cx, cy);
        if (m1 < TC[p1Sel]) say("Not enough money for a " + TN[p1Sel] + "!");
        else if (!valid(parseColumn(label), parseRow(label))) say(label + " is not buildable (path, barn or tower)!");
        else {
            Tower t = new Tower(p1Sel, cx, cy); t.pending = true; towers.add(t); m1 -= TC[p1Sel]; p1Place = false;
            say(TN[p1Sel] + " placed at " + label + " - choose CONFIRM / READY to keep it");
        }
    }

    void p1Input() {
        if (hack1) { if (kp(Keys.E)) bar1 += 6; return; }
        if (ready1) { if (kp(Keys.E)) toggleReady(1); return; }   // ready players can un-ready from either tab
        if (p1Place) {                                              // placement sub-menu: letter, number, confirm, cancel
            if (kp(Keys.A)) p1Focus = Math.max(0, p1Focus - 1);
            if (kp(Keys.D)) p1Focus = Math.min(3, p1Focus + 1);
            if (kp(Keys.W) || kp(Keys.S)) {
                int dir = kp(Keys.W) ? 1 : -1;
                if (p1Focus == 0) cx = (cx + dir + COLS) % COLS; else if (p1Focus == 1) cy = (cy + dir + ROWS) % ROWS;
            }
            if (kp(Keys.E)) { if (p1Focus == 2) tryPlaceP1(); else if (p1Focus == 3) p1Place = false; }
            return;
        }
        if (kp(Keys.F)) { p1Tab = 1 - p1Tab; p1Sel = 0; }
        int n = p1Tab == 0 ? 9 : Math.max(1, towers.size());
        if (kp(Keys.W) || kp(Keys.A)) p1Sel = (p1Sel + n - 1) % n;
        if (kp(Keys.S) || kp(Keys.D)) p1Sel = (p1Sel + 1) % n;
        if (!kp(Keys.E)) return;
        if (p1Tab == 0) {
            if (p1Sel < 3) { if (m1 >= TC[p1Sel]) { p1Place = true; p1Focus = 0; } else say("Not enough money for a " + TN[p1Sel] + "!"); }
            else if (p1Sel < 8) {
                int b = p1Sel - 3;
                if (b1[b]) say(B1N[b] + " was already bought this wave!");
                else if (m1 < B1C[b]) say("Not enough money for " + B1N[b] + "!");
                else { m1 -= B1C[b]; b1[b] = true; useBooster(1, b); say(B1N[b] + " bought!"); }
            } else toggleReady(1);
        } else if (!towers.isEmpty() && p1Sel < towers.size()) {
            Tower t = towers.get(p1Sel);
            if (!t.canUpgrade()) say("That tower is at max level!");
            else if (m1 < t.upgradeCost()) say("Not enough money to upgrade!");
            else { m1 -= t.upgradeCost(); t.upgrade(); }
        }
    }

    void p2Input() {
        if (hack2) { if (kp(Keys.ENTER)) bar2 += 6; return; }
        if (ready2) { if (kp(Keys.ENTER)) toggleReady(2); return; }
        if (kp(Keys.SLASH)) { p2Tab = 1 - p2Tab; p2Sel = 0; }
        int n = p2Tab == 0 ? 9 : 3;
        if (kp(Keys.UP) || kp(Keys.LEFT)) p2Sel = (p2Sel + n - 1) % n;
        if (kp(Keys.DOWN) || kp(Keys.RIGHT)) p2Sel = (p2Sel + 1) % n;
        if (!kp(Keys.ENTER)) return;
        if (p2Tab == 0) {
            if (p2Sel < 3) { if (m2 >= EC[p2Sel]) { m2 -= EC[p2Sel]; p2Queue.add(p2Sel); } else say("Not enough money for " + EN[p2Sel] + " corn!"); }
            else if (p2Sel < 8) {
                int b = p2Sel - 3;
                if (b2[b]) say(B2N[b] + " was already bought this wave!");
                else if (m2 < B2C[b]) say("Not enough money for " + B2N[b] + "!");
                else { m2 -= B2C[b]; b2[b] = true; useBooster(2, b); say(B2N[b] + " bought!"); }
            } else toggleReady(2);
        } else if (p2Lvl[p2Sel] >= MAX_LEVEL) say(EN[p2Sel] + " is at max level!");
        else if (m2 < EUC[p2Sel]) say("Not enough money to upgrade!");
        else { m2 -= EUC[p2Sel]; p2Lvl[p2Sel]++; }
    }

    /** One side menu (used for both players). */
    void sidePanel(float x, float w, Color bg, String title, String[] tabs, int tab, String[] lines, int sel, String info, String[] caps, boolean hackedNow, float barV) {
        rc(x, 0, w, 680, bg); rc(x == 0 ? w - 3 : x, 0, 3, 680, AMBER);
        txt(title, x + 12, 672, 1.15f, new Color(AMBER).lerp(Color.WHITE, .35f), false);
        float tw = (w - 20) / 2f;
        for (int i = 0; i < 2; i++) { rc(x + 10 + i * tw, 628, tw - 4, 26, i == tab ? AMBER : SLATE); txt(tabs[i], x + 10 + i * tw + (tw - 4) / 2, 648, 1f, i == tab ? NAVY : LIGHT, true); }
        for (int i = 0; i < caps.length; i++) txt(caps[i], x + 12, 74 - 18 * i, .9f, GOLD, false);
        if (hackedNow) {
            txt("YOU GOT HACKED!\nMash your select key\nto fill the bar!", x + 12, 600, 1.3f, new Color(1f, .4f, .4f, 1), false);
            bar(x + 12, 480, w - 24, 30, barV / 100f, LIME); return;
        }
        int visible = 10, n = lines.length, start = Math.max(0, Math.min(sel - 4, n - visible));
        for (int i = start; i < Math.min(n, start + visible); i++) {
            float y = 616 - 26 * (i - start);
            if (i == sel) rc(x + 6, y - 20, w - 18, 24, OLIVE);
            txt(lines[i], x + 12, y, 1f, Color.WHITE, false);
        }
        txt(info, x + 12, 616 - 26 * Math.min(n, visible) - 14, .93f, LIGHT, false);
    }

    void drawMPUI() {
        drawWorldOverlay();
        rc(0, 680, W, 40, HUD); cornerBrackets(); drawMessage();
        txt("WAVE " + wave + "/" + MP_WAVES, 280, 710, 1.4f, Color.WHITE, false);
        if (!waveActive) txt("BUY TIME: " + (int) Math.ceil(Math.max(0, buyT)), 520, 710, 1.4f, GOLD, false);
        else txt("WAVE IN PROGRESS", 480, 710, 1.4f, new Color(1f, .5f, .4f, 1), false);
        txt("P1 $" + m1 + "  pts " + pts1, 10, 710, 1.1f, new Color(.55f, .75f, 1f, 1), false);
        txt("P2 $" + m2 + "  pts " + pts2, 1060, 710, 1.1f, new Color(1f, .6f, .5f, 1), false);
        if (waveActive) return;

        // ----- Player 1 (left): Towers / Upgrades -----
        if (p1Place) {
            ghost(p1Sel, cx, cy, valid(cx, cy) && m1 >= TC[p1Sel]);
            txt(cellLabel(cx, cy), cx * CS + 20, cy * CS + 30, .95f, Color.WHITE, true);
            for (int c = 0; c < COLS; c++) txt(ALPHABET.substring(c, c + 1), c * CS + 20, 14, .85f, LIGHT, true);
            for (int r = 0; r < ROWS; r++) txt("" + (r + 1), 1024, r * CS + 26, .8f, LIGHT, true);
        } else if (p1Tab == 1 && !towers.isEmpty() && p1Sel < towers.size()) { Tower t = towers.get(p1Sel); outline(t.col * CS, t.row * CS, CS, CS, 3, GOLD); }
        String[] l1; String info1;
        if (p1Place) {
            l1 = new String[]{"Column letter:   < " + ALPHABET.substring(cx, cx + 1) + " >", "Row number:   < " + (cy + 1) + " >", "[ CONFIRM PURCHASE ]", "[ CANCEL ]"};
            info1 = "Placing " + TN[p1Sel] + " ($" + TC[p1Sel] + ")\nCell " + cellLabel(cx, cy) + "\n\nw/s change the letter or number\na/d move between the options\ne presses the highlighted option";
        } else if (p1Tab == 0) {
            l1 = new String[9];
            for (int i = 0; i < 3; i++) l1[i] = TN[i] + "  $" + TC[i];
            for (int i = 0; i < 5; i++) l1[i + 3] = B1N[i] + "  $" + B1C[i] + (b1[i] ? " (owned)" : "");
            l1[8] = ready1 ? "READY! (e to undo)" : "CONFIRM / READY";
            info1 = p1Sel < 3 ? towerInfo(p1Sel, 0) : p1Sel < 8 ? B1N[p1Sel - 3] + ": " + B1D[p1Sel - 3] : "The wave starts when both players\nare ready or time runs out.\nUnconfirmed purchases are cancelled.";
        } else {
            l1 = new String[Math.max(1, towers.size())];
            if (towers.isEmpty()) l1[0] = "(no towers yet)";
            for (int i = 0; i < towers.size(); i++) { Tower t = towers.get(i); l1[i] = TN[t.type] + " L" + t.level + " @" + cellLabel(t.col, t.row) + (t.canUpgrade() ? "  up $" + t.upgradeCost() : "  MAX"); }
            info1 = towers.isEmpty() || p1Sel >= towers.size() ? "" : towerInfo(towers.get(p1Sel).type, towers.get(p1Sel).level);
        }
        sidePanel(0, 260, P1_BG, "PLAYER 1 - FARMER", new String[]{"Towers", "Upgrades"}, p1Tab, l1, p1Place ? p1Focus : p1Sel, info1,
                new String[]{"wasd to move", "e to select", "f to switch tabs"}, hack1, bar1);

        // ----- Player 2 (right): Enemies / Upgrades -----
        String[] l2; String info2;
        if (p2Tab == 0) {
            l2 = new String[9];
            for (int i = 0; i < 3; i++) l2[i] = EN[i] + " corn  $" + EC[i];
            for (int i = 0; i < 5; i++) l2[i + 3] = B2N[i] + "  $" + B2C[i] + (b2[i] ? " (owned)" : "");
            l2[8] = ready2 ? "READY! (Enter to undo)" : "CONFIRM / READY";
            int q0 = 0, q1 = 0, q2 = 0;
            for (int t : p2Queue) { if (t == 0) q0++; else if (t == 1) q1++; else q2++; }
            info2 = (p2Sel < 3 ? enemyInfo(p2Sel, p2Lvl[p2Sel]) : p2Sel < 8 ? B2N[p2Sel - 3] + ": " + B2D[p2Sel - 3] : "The wave starts when both players\nare ready or time runs out.")
                    + "\n\nQueued: " + q0 + " easy, " + q1 + " medium, " + q2 + " hard";
        } else {
            l2 = new String[3];
            for (int i = 0; i < 3; i++) l2[i] = EN[i] + " L" + p2Lvl[i] + (p2Lvl[i] < MAX_LEVEL ? "  up $" + EUC[i] : "  MAX");
            info2 = enemyInfo(p2Sel, p2Lvl[p2Sel]);
        }
        sidePanel(1040, 240, P2_BG, "PLAYER 2 - CYBERCORN", new String[]{"Enemies", "Upgrades"}, p2Tab, l2, p2Sel, info2,
                new String[]{"arrow keys to move", "Enter to select", "/ to switch tabs"}, hack2, bar2);
        // enemy preview sprite
        if (!hack2 && p2Tab == 0 && p2Sel < 3) uspr(enemyFrames[p2Sel][(int) (time * 6) % 4], 1180, 570, 64, 64);
        if (!hack1 && !p1Place && p1Tab == 0 && p1Sel < 3) uspr(idle[p1Sel][0], 190, 570, 64, 64);
    }

    @Override public void dispose() { sr.dispose(); sb.dispose(); font.dispose(); for (Texture t : textures) t.dispose(); }
}