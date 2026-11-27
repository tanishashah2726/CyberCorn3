package io.github.tanishashah2726.cybercorn;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;

public class Cybercorn extends ApplicationAdapter {
    static final int W = 1280, H = 720, CS = 40, COLS = 26, ROWS = 17;

    enum S { MENU, INSTR, SP, MP, END }

    // ---------- data tables ----------
    static final String[] TN = {"Scarecrow", "Microwave", "Farmer"};
    static final String[] TD = {"Summons crows", "Shoots fireballs", "Shoots pitchforks"};
    static final int[] TR = {30, 20, 45}, TRU = {5, 3, 3}, TDM = {10, 15, 5}, TDU = {5, 3, 5}, TC = {30, 40, 60}, TUC = {40, 45, 50};
    static final float[] TS = {0.7f, 1f, 0.3f};
    static final Color[] TCOL = {new Color(.6f, .4f, .2f, 1), new Color(.8f, .8f, .85f, 1), new Color(.3f, .5f, .9f, 1)};

    static final String[] EN = {"Easy", "Medium", "Hard"};
    static final int[] ROB = {20, 50, 80}, EHP = {40, 75, 150}, EDM = {5, 10, 15}, ESP = {10, 5, 2},
            EC = {30, 40, 60}, EUH = {10, 25, 45}, EUD = {10, 15, 30}, EUC = {40, 45, 50};

    static final String[] B1N = {"Sabotage", "Slow Down", "Fire Up", "Hacked", "Security"};
    static final int[] B1C = {50, 50, 60, 40, 20};
    static final String[] B1D = {"2 random enemies slower\nand weaker (1 wave)", "All enemies half speed\n(1 wave)",
            "Towers shoot twice as fast\n(1 wave)", "Other player must mash their\nselect key (buy time only)", "Reflects a hack back\nat the other player"};
    static final String[] B2N = {"Sabotage", "Speed Boost", "Teleportation", "Hacked", "Security"};
    static final int[] B2C = {50, 50, 60, 40, 20};
    static final String[] B2D = {"1 random tower slower\nand weaker (1 wave)", "All enemies double speed\n(1 wave)",
            "Enemies spawn at the path's\nhalf-way point", "Other player must mash their\nselect key (buy time only)", "Reflects a hack back\nat the other player"};

    static final Color TAN = new Color(.85f, .72f, .35f, 1), PANEL = new Color(.04f, .07f, .12f, .88f),
            HUD = new Color(0, 0, 0, .85f), ORANGE = new Color(1f, .65f, .1f, 1), GRAY = new Color(.4f, .4f, .4f, 1);

    class Tw { int type, c, r, lvl, spent; float cd; boolean sab;
        float range() { return (TR[type] + TRU[type] * lvl) * 8f; }
        int dmg() { return TDM[type] + TDU[type] * lvl; } }
    class En { int type; float hp, maxhp, spd, dist; int dmg; }
    class T { String s; float x, y, sc; Color c; boolean center; }

    // ---------- engine ----------
    S state = S.MENU;
    ShapeRenderer sr; SpriteBatch sb; BitmapFont font; GlyphLayout gl = new GlyphLayout();
    OrthographicCamera cam; FitViewport vp; Random rnd = new Random();
    ArrayList<T> texts = new ArrayList<>();
    float mx, my, time; boolean click;

    // ---------- path ----------
    int[][] WP = {{0, 3}, {5, 3}, {5, 13}, {11, 13}, {11, 5}, {17, 5}, {17, 12}, {22, 12}, {22, 8}, {23, 8}};
    float[] px, py, segLen; float total;
    boolean[][] road = new boolean[32][18], menuWall = new boolean[32][18];

    // ---------- game state ----------
    ArrayList<Tw> towers; ArrayList<En> enemies, spawnQ; ArrayList<float[]> shots; ArrayList<Integer> p2Queue;
    int wave, barnHp, m1, m2, pts1, pts2; float spawnT, enemyMul = 1, buyT, acc1;
    boolean waveActive, teleport, fireUp; String endMsg = "";
    // single player
    boolean panelOpen, hacked; int selTool = -1, secLvl; Tw selTower; float hackTimer, hackBar;
    // multiplayer
    int p1Tab, p1Sel, cx, cy, p2Tab, p2Sel; boolean p1Place, hack1, hack2, sec1, sec2, ready1, ready2;
    float bar1, bar2; boolean[] b1 = new boolean[5], b2 = new boolean[5]; int[] p2Lvl = new int[3];

    @Override public void create() {
        cam = new OrthographicCamera(); vp = new FitViewport(W, H, cam); vp.apply(true);
        sr = new ShapeRenderer(); sb = new SpriteBatch(); font = new BitmapFont();
        int n = WP.length; px = new float[n]; py = new float[n]; segLen = new float[n - 1];
        for (int i = 0; i < n; i++) { px[i] = WP[i][0] * CS + CS / 2f; py[i] = WP[i][1] * CS + CS / 2f; }
        for (int i = 0; i < n - 1; i++) {
            segLen[i] = Math.abs(px[i + 1] - px[i]) + Math.abs(py[i + 1] - py[i]); total += segLen[i];
            for (int c = Math.min(WP[i][0], WP[i + 1][0]); c <= Math.max(WP[i][0], WP[i + 1][0]); c++)
                for (int r = Math.min(WP[i][1], WP[i + 1][1]); r <= Math.max(WP[i][1], WP[i + 1][1]); r++) road[c][r] = true;
        }
        for (int c = 0; c < 32; c++) for (int r = 0; r < 18; r++) menuWall[c][r] = (c % 4 == 0 && r % 3 != 1) || (r % 4 == 0 && c % 3 != 1);
        reset();
    }

    @Override public void resize(int w, int h) { vp.update(w, h, true); }

    void reset() {
        towers = new ArrayList<>(); enemies = new ArrayList<>(); spawnQ = new ArrayList<>(); shots = new ArrayList<>(); p2Queue = new ArrayList<>();
        waveActive = false; enemyMul = 1; teleport = fireUp = hacked = false; selTool = -1; selTower = null; secLvl = 0;
        p2Lvl = new int[3]; pts1 = pts2 = 0; hack1 = hack2 = sec1 = sec2 = ready1 = ready2 = false; p1Place = false;
        b1 = new boolean[5]; b2 = new boolean[5]; p1Tab = p2Tab = p1Sel = p2Sel = 0; cx = cy = 0;
        wave = 1; barnHp = 100; m1 = m2 = 50; panelOpen = true;
    }

    // ---------- main loop ----------
    @Override public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.05f); time += dt;
        Vector3 v = vp.unproject(new Vector3(Gdx.input.getX(), Gdx.input.getY(), 0)); mx = v.x; my = v.y;
        click = Gdx.input.justTouched() && !Gdx.input.isButtonJustPressed(Buttons.RIGHT);
        texts.clear();
        ScreenUtils.clear(0, 0, 0, 1);
        sr.setProjectionMatrix(cam.combined); sb.setProjectionMatrix(cam.combined);
        Gdx.gl.glEnable(GL20.GL_BLEND); Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        vp.apply();
        sr.begin(ShapeRenderer.ShapeType.Filled);
        switch (state) {
            case MENU: drawMenu(); break;
            case INSTR: drawInstr(); break;
            case SP: runSP(dt); break;
            case MP: runMP(dt); break;
            case END: drawEnd(); break;
        }
        sr.end();
        sb.begin();
        for (T t : texts) {
            font.setColor(t.c); font.getData().setScale(t.sc);
            if (t.center) { gl.setText(font, t.s); font.draw(sb, t.s, t.x - gl.width / 2f, t.y); } else font.draw(sb, t.s, t.x, t.y);
        }
        sb.end();
        font.getData().setScale(1);
    }

    // ---------- helpers ----------
    void rc(float x, float y, float w, float h, Color c) { sr.setColor(c); sr.rect(x, y, w, h); }
    void txt(String s, float x, float y, float sc, Color c, boolean center) {
        T t = new T(); t.s = s; t.x = x; t.y = y; t.sc = sc; t.c = c; t.center = center; texts.add(t);
    }
    void txt(String s, float x, float y) { txt(s, x, y, 1f, Color.WHITE, false); }
    boolean hit(float x, float y, float bx, float by, float bw, float bh) { return x >= bx && x <= bx + bw && y >= by && y <= by + bh; }
    boolean kp(int k) { return Gdx.input.isKeyJustPressed(k); }
    boolean btn(String s, float x, float y, float w, float h, boolean en) {
        boolean hv = hit(mx, my, x, y, w, h);
        rc(x, y, w, h, !en ? GRAY : hv ? new Color(1f, .85f, .3f, 1) : ORANGE);
        txt(s, x + w / 2, y + h / 2 + 9, 1.2f, Color.BLACK, true);
        if (en && hv && click) { click = false; return true; }
        return false;
    }
    void bar(float x, float y, float w, float h, float frac, Color c) {
        rc(x, y, w, h, new Color(.2f, 0, 0, 1)); rc(x, y, w * Math.max(0, Math.min(1, frac)), h, c);
    }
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
    Tw towerAt(int c, int r) { for (Tw t : towers) if (t.c == c && t.r == r) return t; return null; }
    boolean valid(int c, int r) { return c >= 0 && c < COLS && r >= 0 && r < ROWS && !road[c][r] && !barnCell(c, r) && towerAt(c, r) == null; }
    void place(int type, int c, int r) { Tw t = new Tw(); t.type = type; t.c = c; t.r = r; t.spent = TC[type]; towers.add(t); }
    String cell(int c, int r) { return "" + (char) ('A' + c) + (r + 1); }
    En mk(int type, int lvl) {
        En e = new En(); e.type = type; e.hp = e.maxhp = EHP[type] + EUH[type] * lvl; e.dmg = EDM[type] + EUD[type] * lvl; e.spd = ESP[type] + 3 * lvl; return e;
    }
    String tinfo(int t, int lvl) {
        return TN[t] + ": " + TD[t] + "\nRange " + (TR[t] + TRU[t] * lvl) + "   Speed " + TS[t] + "s\nDamage " + (TDM[t] + TDU[t] * lvl)
                + "   Cost $" + TC[t] + "\nUpgrade: +" + TRU[t] + " range, +" + TDU[t] + " dmg, $" + TUC[t];
    }
    String einfo(int t, int lvl) {
        return EN[t] + " corn (" + ROB[t] + "% robot)\nHealth " + (EHP[t] + EUH[t] * lvl) + "   Barn dmg " + (EDM[t] + EUD[t] * lvl)
                + "\nSpeed " + (ESP[t] + 3 * lvl) + "   Cost $" + EC[t] + "\nUpgrade $" + EUC[t] + "  (level " + lvl + "/5)";
    }

    // ---------- menu ----------
    void drawMenu() {
        rc(0, 0, W, H, new Color(.85f, .7f, .2f, 1));
        for (int c = 0; c < 32; c++) for (int r = 0; r < 18; r++)
            if (menuWall[c][r]) rc(c * CS, r * CS, CS, CS, new Color(.2f, .5f, .15f, 1));
        rc(380, 140, 520, 520, new Color(0, 0, 0, .55f));
        txt("CYBERCORN", W / 2f, 630, 4f, new Color(1f, .9f, .2f, 1), true);
        txt("Revenge of the Popcorn", W / 2f, 560, 1.5f, Color.WHITE, true);
        if (btn("Single Player", 490, 440, 300, 55, true)) { reset(); state = S.SP; }
        if (btn("Multiplayer", 490, 370, 300, 55, true)) { reset(); state = S.MP; buyT = 60; }
        if (btn("Instructions", 490, 300, 300, 55, true)) state = S.INSTR;
    }

    void drawInstr() {
        rc(0, 0, W, H, new Color(.05f, .12f, .05f, 1));
        txt("HOW TO PLAY", W / 2f, 700, 2.5f, new Color(1f, .9f, .2f, 1), true);
        String s = "Old Farmer Hank turned your cousins into popcorn. Now the corn is back - half corn, half ROBOT - and it wants revenge on his barn!\n\n"
                + "SINGLE PLAYER (mouse)\n"
                + "- Start on wave 1 with $50. The barn has 100 health. Click a tower in the right panel, then click the map to place it (right-click cancels).\n"
                + "- Click a placed tower to see its stats on the left, upgrade it (max 5 upgrades) or sell it. Press PLAY (top right) to launch the next wave.\n"
                + "- Enemies that reach the barn hurt it: -5 easy, -10 medium, -15 hard. Beat a wave to earn $25. Enemies upgrade every 5 waves.\n"
                + "- HACKS! Every 15 seconds in a wave the cyber-corn hacks you: towers get half speed and damage, enemies go double speed, and the screen\n"
                + "  fills with static. Mash the mouse or SPACE to fill the bar before it drains! Buy Security ($20) to add 5 seconds between hacks.\n\n"
                + "MULTIPLAYER (same keyboard, 5 waves, 60 second buy phase before each wave)\n"
                + "- Player 1 (Farmer): W/A/S/D move through the menu, E selects, F switches Buy/Upgrade tab. After picking a tower, W/A/S/D moves the\n"
                + "  grid cursor (letter = column, number = row), E confirms placement, Q cancels. Pick CONFIRM / READY when done.\n"
                + "- Player 2 (Cybercorn): Arrow keys move, ENTER selects, / switches Buy/Upgrade tab. Buy enemies (they march out in the order bought),\n"
                + "  boosters and enemy upgrades. Pick CONFIRM / READY when done.\n"
                + "- Points: P1 gets 1 point per 5 seconds plus the leftover health of any enemy reaching the barn. P2 gets 1 point per hit and 5 per kill.\n"
                + "  Most points after wave 5 wins. Hacked: the victim must mash their select key to finish a bar. Security reflects hacks.";
        txt(s, 40, 660, 1.1f, Color.WHITE, false);
        if (btn("Back", 40, 20, 140, 45, true) || kp(Keys.ESCAPE)) state = S.MENU;
    }

    void drawEnd() {
        rc(0, 0, W, H, new Color(.05f, .05f, .08f, 1));
        txt("GAME OVER", W / 2f, 520, 3.5f, new Color(1f, .3f, .2f, 1), true);
        txt(endMsg, W / 2f, 420, 1.8f, Color.WHITE, true);
        if (btn("Main Menu", 490, 220, 300, 55, true)) state = S.MENU;
    }

    void endGame() {
        state = S.END;
        if (hasBothPlayers) {
            if (barnHp <= 0) endMsg = "The barn was destroyed - Player 2 (Cybercorn) wins!\nP1 " + pts1 + " pts   P2 " + pts2 + " pts";
            else endMsg = (pts1 > pts2 ? "Player 1 (Farmer) wins!" : pts2 > pts1 ? "Player 2 (Cybercorn) wins!" : "It's a tie!")
                    + "\nP1 " + pts1 + " pts   P2 " + pts2 + " pts";
        } else endMsg = "The cyber-corn destroyed your barn!\nYou reached wave " + wave + ".";
    }
    boolean hasBothPlayers; // true while in multiplayer

    // ---------- shared wave simulation ----------
    void updateWave(float dt) {
        boolean mp = hasBothPlayers;
        float tm = hacked ? 2f : 1f;
        spawnT -= dt;
        if (!spawnQ.isEmpty() && spawnT <= 0) { En e = spawnQ.remove(0); e.dist = teleport ? total / 2 : 0; enemies.add(e); spawnT = 0.8f; }
        for (int i = enemies.size() - 1; i >= 0; i--) {
            En e = enemies.get(i); e.dist += e.spd * 8 * enemyMul * tm * dt;
            if (e.dist >= total) { barnHp -= e.dmg; if (mp) pts1 += Math.max(0, (int) e.hp); enemies.remove(i); }
        }
        for (Tw t : towers) {
            t.cd -= dt; if (t.cd > 0) continue;
            float tx = t.c * CS + CS / 2f, ty = t.r * CS + CS / 2f; En best = null;
            for (En e : enemies) {
                float[] p = pos(e.dist);
                if (Math.hypot(p[0] - tx, p[1] - ty) <= t.range() && (best == null || e.dist > best.dist)) best = e;
            }
            if (best != null) {
                float[] p = pos(best.dist);
                best.hp -= t.dmg() * (hacked ? .5f : 1f) * (t.sab ? .5f : 1f);
                if (mp) pts2++;
                shots.add(new float[]{tx, ty, p[0], p[1], .12f});
                if (best.hp <= 0) { enemies.remove(best); if (mp) pts2 += 5; }
                t.cd = TS[t.type] * (fireUp ? .5f : 1f) * (hacked ? 2f : 1f) * (t.sab ? 2f : 1f);
            }
        }
        for (int i = shots.size() - 1; i >= 0; i--) { shots.get(i)[4] -= dt; if (shots.get(i)[4] <= 0) shots.remove(i); }
        if (barnHp <= 0) { barnHp = 0; endGame(); return; }
        if (waveActive && spawnQ.isEmpty() && enemies.isEmpty()) endWave();
    }

    void endWave() {
        waveActive = false; shots.clear(); enemyMul = 1; teleport = fireUp = false;
        for (Tw t : towers) t.sab = false;
        b1 = new boolean[5]; b2 = new boolean[5]; sec1 = sec2 = false;
        wave++; m1 += 40;
        if (hasBothPlayers) {
            m2 += 40;
            if (wave > 5) { endGame(); return; }
            buyT = 60; ready1 = ready2 = false; p1Place = false;
        } else { hacked = false; hackTimer = 0; }
    }

    // ---------- drawing the world ----------
    void drawWorld() {
        rc(0, 0, W, H, new Color(.07f, .16f, .07f, 1));
        for (int c = 0; c < 32; c++) for (int r = 0; r < 17; r++) {
            if (road[c][r]) rc(c * CS, r * CS, CS, CS, TAN);
            else { float s = ((c * 7 + r * 13) % 3) * .03f; rc(c * CS + 1, r * CS + 1, CS - 2, CS - 2, new Color(.12f + s, .3f + s, .1f, 1)); }
        }
        // barn
        rc(960, 260, 80, 100, new Color(.7f, .1f, .1f, 1)); sr.setColor(.45f, .05f, .05f, 1); sr.triangle(950, 360, 1050, 360, 1000, 420);
        rc(985, 260, 30, 50, new Color(.35f, .2f, .1f, 1));
        bar(960, 235, 80, 10, barnHp / 100f, Color.GREEN);
        txt("BARN " + barnHp, 1000, 232, 1f, Color.WHITE, true);
        if (selTower != null && state == S.SP)
            { sr.setColor(1, 1, 1, .15f); sr.circle(selTower.c * CS + 20, selTower.r * CS + 20, selTower.range()); }
        for (Tw t : towers) {
            rc(t.c * CS + 4, t.r * CS + 4, CS - 8, CS - 8, TCOL[t.type]);
            for (int i = 0; i < t.lvl; i++) rc(t.c * CS + 6 + i * 6, t.r * CS + 6, 4, 4, Color.WHITE);
            if (t.sab) rc(t.c * CS + 4, t.r * CS + 30, CS - 8, 4, Color.RED);
        }
        for (En e : enemies) {
            float[] p = pos(e.dist);
            rc(p[0] - 7, p[1] - 10, 14, 22, new Color(.95f, .85f, .2f, 1));
            rc(p[0] - 7, p[1] - 10, 14, 22 * ROB[e.type] / 100f, new Color(.5f, .55f, .6f, 1));
            rc(p[0] - 3, p[1] + 4, 6, 3, Color.RED);
            rc(p[0] - 5, p[1] + 12, 10, 4, new Color(.1f, .6f, .1f, 1)); // husk leaves
            bar(p[0] - 10, p[1] + 18, 20, 3, e.hp / e.maxhp, Color.GREEN);
        }
        for (float[] s : shots) { sr.setColor(1f, .95f, .6f, 1); sr.rectLine(s[0], s[1], s[2], s[3], 2); }
        // security camera look
        rc(0, 0, W, H, new Color(0, .15f, 0, .1f));
        for (int y = 0; y < 680; y += 6) rc(0, y, W, 1, new Color(0, 0, 0, .12f));
    }

    void ghost(int type, int c, int r, boolean ok) {
        if (c < 0 || c >= COLS || r < 0 || r >= ROWS) return;
        rc(c * CS, r * CS, CS, CS, ok ? new Color(0, 1, 0, .4f) : new Color(1, 0, 0, .4f));
        sr.setColor(1, 1, 1, .15f); sr.circle(c * CS + 20, r * CS + 20, (TR[type]) * 8f);
    }

    // ---------- single player ----------
    float panelX() { return panelOpen ? 1040 : 1280; }
    boolean overUI() {
        return my >= 680 || (panelOpen && mx >= 1040) || hit(mx, my, panelX() - 24, 340, 24, 60) || (selTower != null && hit(mx, my, 10, 100, 280, 330));
    }

    void startWaveSP() {
        spawnQ.clear(); int lvl = (wave - 1) / 5; ArrayList<Integer> ty = new ArrayList<>();
        for (int i = 0; i < 3 + wave * 2; i++) ty.add(0);
        if (wave >= 3) for (int i = 0; i < wave - 2; i++) ty.add(1);
        if (wave >= 6) for (int i = 0; i < wave - 5; i++) ty.add(2);
        Collections.shuffle(ty, rnd);
        for (int t : ty) spawnQ.add(mk(t, lvl));
        waveActive = true; hackTimer = 0; hacked = false; selTool = -1; spawnT = 0;
    }

    void runSP(float dt) {
        hasBothPlayers = false;
        if (kp(Keys.ESCAPE)) { state = S.MENU; return; }
        if (waveActive) {
            if (hacked) {
                if (click || kp(Keys.SPACE)) hackBar += 10;
                click = false; hackBar = Math.max(0, hackBar - 30 * dt);
                if (hackBar >= 100) { hacked = false; hackTimer = 0; }
            } else {
                hackTimer += dt;
                if (hackTimer >= 15 + 5 * secLvl) { hacked = true; hackBar = 40; }
            }
            updateWave(dt);
            if (state != S.SP) return;
        }
        drawWorld();
        // ghost
        int hc = (int) (mx / CS), hr = (int) (my / CS);
        if (selTool >= 0 && !overUI()) ghost(selTool, hc, hr, valid(hc, hr) && m1 >= TC[selTool]);
        // HUD
        rc(0, 680, W, 40, HUD);
        txt("CAM-01   WAVE " + wave + "    $" + m1, 10, 710, 1.4f, Color.WHITE, false);
        if ((int) (time * 2) % 2 == 0) { sr.setColor(1, 0, 0, 1); sr.circle(520, 700, 6); }
        txt("REC", 535, 708, 1.2f, Color.RED, false);
        if (hacked) txt("!! HACKED !!", 640, 708, 1.4f, Color.RED, false);
        if (btn(waveActive ? "..." : "PLAY >", 1170, 684, 100, 32, !waveActive)) startWaveSP();
        // right panel
        if (panelOpen) {
            rc(1040, 0, 240, 680, PANEL);
            txt("TOWERS", 1160, 665, 1.4f, ORANGE, true);
            for (int i = 0; i < 3; i++) {
                float y = 585 - 85 * i; boolean hv = hit(mx, my, 1050, y, 220, 70);
                rc(1050, y, 220, 70, selTool == i ? new Color(.2f, .7f, .2f, 1) : hv ? new Color(.3f, .3f, .4f, 1) : new Color(.18f, .18f, .25f, 1));
                rc(1056, y + 6, 12, 58, TCOL[i]);
                txt(TN[i] + "   $" + TC[i], 1076, y + 62, 1.2f, Color.WHITE, false);
                txt(TD[i] + "\nRange " + TR[i] + "  Speed " + TS[i] + "s  Dmg " + TDM[i], 1076, y + 40, .9f, Color.LIGHT_GRAY, false);
                if (hv && click) { click = false; if (m1 >= TC[i]) { selTool = i; selTower = null; } }
            }
            float y = 320; boolean hv = hit(mx, my, 1050, y, 220, 70);
            rc(1050, y, 220, 70, hv ? new Color(.3f, .3f, .4f, 1) : new Color(.18f, .18f, .25f, 1));
            txt("SECURITY   $20", 1066, y + 62, 1.2f, Color.CYAN, false);
            txt("Hack gap +5s (now " + (15 + 5 * secLvl) + "s)", 1066, y + 40, .9f, Color.LIGHT_GRAY, false);
            if (hv && click) { click = false; if (m1 >= 20) { m1 -= 20; secLvl++; } }
            txt("Click a tower, then click\nthe map. Right-click cancels.\nClick a placed tower for stats.", 1056, 280, .9f, Color.LIGHT_GRAY, false);
        }
        if (btn(panelOpen ? ">" : "<", panelX() - 24, 340, 24, 60, true)) panelOpen = !panelOpen;
        // tower stats (left)
        if (selTower != null) {
            Tw t = selTower; rc(10, 100, 280, 330, PANEL);
            txt(TN[t.type], 20, 420, 1.5f, ORANGE, false);
            txt(TD[t.type] + "\nLevel " + t.lvl + "/5\nRange " + (TR[t.type] + TRU[t.type] * t.lvl) + "\nSpeed " + TS[t.type] + "s per shot\nDamage " + t.dmg(), 20, 392, 1.1f, Color.WHITE, false);
            txt(t.lvl < 5 ? "Upgrade: Range +" + TRU[t.type] + ", Dmg +" + TDU[t.type] + "\nUpgrade cost $" + TUC[t.type] : "MAX LEVEL", 20, 270, 1.1f, Color.YELLOW, false);
            txt("Sell value $" + t.spent / 2, 20, 215, 1.1f, Color.WHITE, false);
            if (btn("Upgrade", 20, 110, 120, 40, t.lvl < 5 && m1 >= TUC[t.type])) { m1 -= TUC[t.type]; t.spent += TUC[t.type]; t.lvl++; }
            if (btn("Sell", 150, 110, 120, 40, true)) { m1 += t.spent / 2; towers.remove(t); selTower = null; }
        }
        
        // hack overlay
        if (hacked) {
            for (int i = 0; i < 400; i++) rc(rnd.nextInt(W), rnd.nextInt(680), 2 + rnd.nextInt(30), 2, new Color(1, 1, 1, .25f + rnd.nextFloat() * .3f));
            rc(390, 300, 500, 90, new Color(0, 0, 0, .8f));
            txt("HACKED!  Click / SPACE to fill the bar!", W / 2f, 380, 1.4f, Color.RED, true);
            bar(410, 315, 460, 30, hackBar / 100f, Color.CYAN);
        }
        // map clicks
        if (click && !overUI()) {
            if (selTool >= 0) {
                if (valid(hc, hr) && m1 >= TC[selTool]) { place(selTool, hc, hr); m1 -= TC[selTool]; if (m1 < TC[selTool]) selTool = -1; }
            } else selTower = towerAt(hc, hr);
        }
        if (Gdx.input.isButtonJustPressed(Buttons.RIGHT)) selTool = -1;
    }

    // ---------- multiplayer ----------
    void hack(int target) {
        boolean tSec = target == 1 ? sec1 : sec2, oSec = target == 1 ? sec2 : sec1; int tgt = target;
        if (tSec) { if (oSec) return; tgt = 3 - target; }
        if (tgt == 1) { hack1 = true; bar1 = 0; } else { hack2 = true; bar2 = 0; }
    }

    void startWaveMP() {
        spawnQ.clear();
        for (int t : p2Queue) spawnQ.add(mk(t, p2Lvl[t]));
        p2Queue.clear();
        if (b1[0]) for (int i = 0; i < 2 && !spawnQ.isEmpty(); i++) { En e = spawnQ.get(rnd.nextInt(spawnQ.size())); e.spd *= .5f; e.dmg /= 2; }
        if (b2[0] && !towers.isEmpty()) towers.get(rnd.nextInt(towers.size())).sab = true;
        enemyMul = 1; if (b1[1]) enemyMul *= .5f; if (b2[1]) enemyMul *= 2;
        teleport = b2[2]; fireUp = b1[2]; hack1 = hack2 = false; p1Place = false;
        waveActive = true; spawnT = 0; acc1 = 0;
    }

    void p1Input() {
        if (hack1) { if (kp(Keys.E)) bar1 += 6; return; }
        if (p1Place) {
            if (kp(Keys.W)) cy = Math.min(ROWS - 1, cy + 1);
            if (kp(Keys.S)) cy = Math.max(0, cy - 1);
            if (kp(Keys.A)) cx = Math.max(0, cx - 1);
            if (kp(Keys.D)) cx = Math.min(COLS - 1, cx + 1);
            if (kp(Keys.E) && valid(cx, cy) && m1 >= TC[p1Sel]) { place(p1Sel, cx, cy); m1 -= TC[p1Sel]; p1Place = false; }
            if (kp(Keys.Q)) p1Place = false;
            return;
        }
        if (kp(Keys.F)) { p1Tab = 1 - p1Tab; p1Sel = 0; }
        int n = p1Tab == 0 ? 9 : Math.max(1, towers.size());
        if (kp(Keys.W) || kp(Keys.A)) p1Sel = (p1Sel + n - 1) % n;
        if (kp(Keys.S) || kp(Keys.D)) p1Sel = (p1Sel + 1) % n;
        if (kp(Keys.E)) {
            if (p1Tab == 0) {
                if (p1Sel < 3) { if (m1 >= TC[p1Sel]) p1Place = true; }
                else if (p1Sel < 8) {
                    int b = p1Sel - 3;
                    if (!b1[b] && m1 >= B1C[b]) { m1 -= B1C[b]; b1[b] = true; if (b == 3) hack(2); if (b == 4) sec1 = true; }
                } else ready1 = !ready1;
            } else if (!towers.isEmpty() && p1Sel < towers.size()) {
                Tw t = towers.get(p1Sel);
                if (t.lvl < 5 && m1 >= TUC[t.type]) { m1 -= TUC[t.type]; t.spent += TUC[t.type]; t.lvl++; }
            }
        }
    }

    void p2Input() {
        if (hack2) { if (kp(Keys.ENTER)) bar2 += 6; return; }
        if (kp(Keys.SLASH)) { p2Tab = 1 - p2Tab; p2Sel = 0; }
        int n = p2Tab == 0 ? 9 : 3;
        if (kp(Keys.UP) || kp(Keys.LEFT)) p2Sel = (p2Sel + n - 1) % n;
        if (kp(Keys.DOWN) || kp(Keys.RIGHT)) p2Sel = (p2Sel + 1) % n;
        if (kp(Keys.ENTER)) {
            if (p2Tab == 0) {
                if (p2Sel < 3) { if (m2 >= EC[p2Sel]) { m2 -= EC[p2Sel]; p2Queue.add(p2Sel); } }
                else if (p2Sel < 8) {
                    int b = p2Sel - 3;
                    if (!b2[b] && m2 >= B2C[b]) { m2 -= B2C[b]; b2[b] = true; if (b == 3) hack(1); if (b == 4) sec2 = true; }
                } else ready2 = !ready2;
            } else if (p2Lvl[p2Sel] < 5 && m2 >= EUC[p2Sel]) { m2 -= EUC[p2Sel]; p2Lvl[p2Sel]++; }
        }
    }

    void listPanel(float x, String title, Color tc, String[] lines, int sel, String info, boolean hacked, float barV) {
        rc(x, 0, x == 0 ? 260 : 240, 680, PANEL);
        txt(title, x + 10, 668, 1.1f, tc, false);
        if (hacked) {
            txt("YOU GOT HACKED!\nMash your select key!", x + 10, 600, 1.3f, Color.RED, false);
            bar(x + 10, 520, 220, 30, barV / 100f, Color.CYAN); return;
        }
        for (int i = 0; i < lines.length; i++) {
            float y = 635 - 26 * i;
            if (i == sel) rc(x + 4, y - 20, 232, 24, new Color(.2f, .5f, .2f, 1));
            txt(lines[i], x + 10, y, 1f, Color.WHITE, false);
        }
        txt(info, x + 10, 635 - 26 * lines.length - 15, .95f, Color.LIGHT_GRAY, false);
    }

    void runMP(float dt) {
        hasBothPlayers = true;
        if (kp(Keys.ESCAPE)) { state = S.MENU; return; }
        if (!waveActive) {
            buyT -= dt;
            if (hack1) { bar1 = Math.max(0, bar1 - 8 * dt); if (bar1 >= 100) hack1 = false; }
            if (hack2) { bar2 = Math.max(0, bar2 - 8 * dt); if (bar2 >= 100) hack2 = false; }
            p1Input(); p2Input();
            if (hack1 && bar1 >= 100) hack1 = false;
            if (hack2 && bar2 >= 100) hack2 = false;
            if (buyT <= 0 || (ready1 && ready2)) startWaveMP();
        } else {
            acc1 += dt; if (acc1 >= 5) { acc1 -= 5; pts1++; }
            updateWave(dt);
            if (state != S.MP) return;
        }
        drawWorld();
        rc(0, 680, W, 40, HUD);
        txt("WAVE " + wave + "/5", 10, 710, 1.4f, Color.WHITE, false);
        if (!waveActive) txt("BUY TIME: " + (int) Math.ceil(Math.max(0, buyT)), 560, 710, 1.4f, Color.YELLOW, false);
        txt("P1 $" + m1 + "  pts " + pts1, 200, 710, 1.2f, new Color(.5f, .8f, 1f, 1), false);
        txt("P2 $" + m2 + "  pts " + pts2, 860, 710, 1.2f, new Color(1f, .6f, .4f, 1), false);
        if (waveActive) return;

        // ----- P1 panel -----
        if (p1Place) {
            ghost(p1Sel, cx, cy, valid(cx, cy) && m1 >= TC[p1Sel]);
            for (int c = 0; c < COLS; c++) txt("" + (char) ('A' + c), c * CS + 14, 14, .9f, Color.WHITE, false);
            for (int r = 0; r < ROWS; r++) txt("" + (r + 1), 1030 - 16, r * CS + 28, .8f, Color.WHITE, false);
        }
        String[] l1;
        String info1;
        if (p1Tab == 0) {
            l1 = new String[9];
            for (int i = 0; i < 3; i++) l1[i] = TN[i] + "  $" + TC[i];
            for (int i = 0; i < 5; i++) l1[i + 3] = B1N[i] + "  $" + B1C[i] + (b1[i] ? " (owned)" : "");
            l1[8] = ready1 ? "READY! (E to undo)" : "CONFIRM / READY";
            info1 = p1Place ? "PLACING " + TN[p1Sel] + "\nCursor: " + cell(cx, cy) + "\nWASD move, E confirm, Q cancel"
                    : p1Sel < 3 ? tinfo(p1Sel, 0) : p1Sel < 8 ? B1N[p1Sel - 3] + ": " + B1D[p1Sel - 3] : "Wave starts when both\nplayers are ready or time ends.";
        } else {
            l1 = new String[Math.max(1, towers.size())];
            if (towers.isEmpty()) l1[0] = "(no towers yet)";
            for (int i = 0; i < towers.size(); i++) { Tw t = towers.get(i); l1[i] = TN[t.type] + " L" + t.lvl + " @" + cell(t.c, t.r) + (t.lvl < 5 ? "  up $" + TUC[t.type] : "  MAX"); }
            info1 = towers.isEmpty() || p1Sel >= towers.size() ? "" : tinfo(towers.get(p1Sel).type, towers.get(p1Sel).lvl);
        }
        listPanel(0, "P1 FARMER - " + (p1Tab == 0 ? "BUY" : "UPGRADES") + " (F)", new Color(.5f, .8f, 1f, 1), l1, p1Sel, info1, hack1, bar1);

        // ----- P2 panel -----
        String[] l2; String info2;
        if (p2Tab == 0) {
            l2 = new String[9];
            for (int i = 0; i < 3; i++) l2[i] = EN[i] + " corn  $" + EC[i];
            for (int i = 0; i < 5; i++) l2[i + 3] = B2N[i] + "  $" + B2C[i] + (b2[i] ? " (owned)" : "");
            l2[8] = ready2 ? "READY! (Enter to undo)" : "CONFIRM / READY";
            int q0 = 0, q1 = 0, q2 = 0; for (int t : p2Queue) { if (t == 0) q0++; else if (t == 1) q1++; else q2++; }
            info2 = (p2Sel < 3 ? einfo(p2Sel, p2Lvl[p2Sel]) : p2Sel < 8 ? B2N[p2Sel - 3] + ": " + B2D[p2Sel - 3] : "Wave starts when both\nplayers are ready or time ends.")
                    + "\n\nQueued: E" + q0 + " M" + q1 + " H" + q2;
        } else {
            l2 = new String[3];
            for (int i = 0; i < 3; i++) l2[i] = EN[i] + " L" + p2Lvl[i] + (p2Lvl[i] < 5 ? "  up $" + EUC[i] : "  MAX");
            info2 = einfo(p2Sel, p2Lvl[p2Sel]);
        }
        listPanel(1040, "P2 CYBERCORN - " + (p2Tab == 0 ? "BUY" : "UPGRADES") + " (/)", new Color(1f, .6f, .4f, 1), l2, p2Sel, info2, hack2, bar2);
    }

    @Override public void dispose() { sr.dispose(); sb.dispose(); font.dispose(); }
}