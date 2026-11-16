
package io.github.tanishashah2726.cybercorn;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.math.Vector2;

import java.util.ArrayList;
import java.util.Iterator;

public class Main extends ApplicationAdapter {

    private ShapeRenderer shapes;
    private SpriteBatch batch;
    private BitmapFont font;

    private static final float WIDTH = 1000;
    private static final float HEIGHT = 700;

    private FitViewport viewport;

    private int money = 200;
    private int lives = 20;
    private int wave = 1;

    private int enemiesSpawned = 0;
    private int enemiesPerWave = 5;

    private float spawnTimer = 0;
    private float waveDelay = 0;

    private boolean gameOver = false;

    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<Tower> towers = new ArrayList<>();
    private final ArrayList<Bullet> bullets = new ArrayList<>();

    private final Vector2 mousePosition = new Vector2();

    private final Vector2[] path = {
        new Vector2(0, 530),
        new Vector2(220, 530),
        new Vector2(220, 350),
        new Vector2(430, 350),
        new Vector2(430, 540),
        new Vector2(700, 540),
        new Vector2(700, 260),
        new Vector2(1000, 260)
    };

    @Override
    public void create() {

        shapes = new ShapeRenderer();
        batch = new SpriteBatch();
        font = new BitmapFont();

        font.getData().setScale(1.2f);

        viewport = new FitViewport(WIDTH, HEIGHT);
        viewport.update(Gdx.graphics.getWidth(),
                        Gdx.graphics.getHeight(), true);
    }

    @Override
    public void resize(int width, int height) {

        viewport.update(width, height, true);
    }

    // ================= GAME LOOP =================

    @Override
    public void render() {

        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);

        ScreenUtils.clear(0.10f, 0.16f, 0.12f, 1);

        viewport.apply();

        shapes.setProjectionMatrix(viewport.getCamera().combined);
        batch.setProjectionMatrix(viewport.getCamera().combined);

        if (!gameOver) {
            update(delta);
        }

        drawGame();
        drawUI();

        if (gameOver) {
            drawGameOver();
        }
    }

    // ================= GAME UPDATE =================

    private void update(float delta) {

        if (enemiesSpawned < enemiesPerWave) {

            spawnTimer += delta;

            if (spawnTimer >= 1.2f) {

                enemies.add(new Enemy(wave));

                enemiesSpawned++;
                spawnTimer = 0;
            }
        }

        Iterator<Enemy> enemyIterator = enemies.iterator();

        while (enemyIterator.hasNext()) {

            Enemy enemy = enemyIterator.next();

            enemy.update(delta);

            if (enemy.health <= 0) {

                money += 20;
                enemyIterator.remove();

            } else if (enemy.finished) {

                lives--;
                enemyIterator.remove();

                if (lives <= 0) {
                    gameOver = true;
                }
            }
        }

        for (Tower tower : towers) {
            tower.update(delta);
        }

        Iterator<Bullet> bulletIterator = bullets.iterator();

        while (bulletIterator.hasNext()) {

            Bullet bullet = bulletIterator.next();

            bullet.update(delta);

            if (!bullet.alive) {
                bulletIterator.remove();
            }
        }

        if (enemiesSpawned >= enemiesPerWave && enemies.isEmpty()) {

            waveDelay += delta;

            if (waveDelay >= 2f) {

                wave++;

                enemiesSpawned = 0;
                enemiesPerWave += 3;

                money += 50;

                waveDelay = 0;
            }
        }

        // Mouse coordinates converted into game coordinates
        if (Gdx.input.justTouched()) {

            mousePosition.set(
                Gdx.input.getX(),
                Gdx.input.getY()
            );

            viewport.unproject(mousePosition);

            placeTower(mousePosition.x, mousePosition.y);
        }

        if (gameOver && Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            restart();
        }
    }

    // ================= ENEMY =================

    private class Enemy {

        float x, y;

        float speed;
        float health;
        float maxHealth;

        int target = 1;

        boolean finished = false;

        Enemy(int currentWave) {

            x = path[0].x;
            y = path[0].y;

            speed = 65 + currentWave * 4;

            maxHealth = 100 + currentWave * 20;
            health = maxHealth;
        }

        void update(float delta) {

            if (target >= path.length) {
                finished = true;
                return;
            }

            Vector2 destination = path[target];

            float dx = destination.x - x;
            float dy = destination.y - y;

            float distance = (float)Math.sqrt(dx * dx + dy * dy);

            if (distance < speed * delta) {

                x = destination.x;
                y = destination.y;

                target++;

                if (target >= path.length) {
                    finished = true;
                }

            } else {

                x += dx / distance * speed * delta;
                y += dy / distance * speed * delta;
            }
        }

        void draw() {

            shapes.setColor(Color.FIREBRICK);
            shapes.circle(x, y, 16);

            shapes.setColor(Color.ORANGE);
            shapes.circle(x, y, 9);

            shapes.setColor(Color.DARK_GRAY);
            shapes.rect(x - 20, y + 23, 40, 6);

            shapes.setColor(Color.GREEN);
            shapes.rect(
                x - 20,
                y + 23,
                40 * Math.max(0, health / maxHealth),
                6
            );
        }
    }

    // ================= TOWER =================

    private class Tower {

        float x, y;

        float range = 140;
        float cooldown = 0;

        Tower(float x, float y) {
            this.x = x;
            this.y = y;
        }

        void update(float delta) {

            cooldown -= delta;

            if (cooldown > 0) return;

            Enemy target = null;
            float closest = Float.MAX_VALUE;

            for (Enemy enemy : enemies) {

                float distance = Vector2.dst(
                    x, y, enemy.x, enemy.y
                );

                if (distance < range && distance < closest) {
                    closest = distance;
                    target = enemy;
                }
            }

            if (target != null) {
                bullets.add(new Bullet(x, y, target));
                cooldown = 0.6f;
            }
        }

        void draw() {

            shapes.setColor(0.2f, 0.7f, 1f, 0.12f);
            shapes.circle(x, y, range);

            shapes.setColor(Color.DARK_GRAY);
            shapes.circle(x, y, 24);

            shapes.setColor(Color.CYAN);
            shapes.circle(x, y, 16);

            shapes.setColor(Color.WHITE);
            shapes.circle(x, y, 7);
        }
    }

    // ================= BULLET =================

    private class Bullet {

        float x, y;
        float speed = 400;

        Enemy target;
        boolean alive = true;

        Bullet(float x, float y, Enemy target) {
            this.x = x;
            this.y = y;
            this.target = target;
        }

        void update(float delta) {

            if (!enemies.contains(target)) {
                alive = false;
                return;
            }

            float dx = target.x - x;
            float dy = target.y - y;

            float distance = (float)Math.sqrt(dx * dx + dy * dy);

            if (distance < speed * delta + 5) {

                target.health -= 25;
                alive = false;

            } else {

                x += dx / distance * speed * delta;
                y += dy / distance * speed * delta;
            }
        }

        void draw() {

            shapes.setColor(Color.YELLOW);
            shapes.circle(x, y, 6);
        }
    }

    // ================= TOWER PLACEMENT =================

    private void placeTower(float x, float y) {

        if (money < 50 || y < 60 || y > HEIGHT) return;

        for (int i = 0; i < path.length - 1; i++) {

            if (distanceToSegment(x, y, path[i], path[i + 1]) < 40) {
                return;
            }
        }

        for (Tower tower : towers) {

            if (Vector2.dst(x, y, tower.x, tower.y) < 45) {
                return;
            }
        }

        towers.add(new Tower(x, y));
        money -= 50;
    }

    private float distanceToSegment(
        float px, float py,
        Vector2 a, Vector2 b
    ) {

        float dx = b.x - a.x;
        float dy = b.y - a.y;

        float lengthSquared = dx * dx + dy * dy;

        float t = ((px - a.x) * dx + (py - a.y) * dy)
            / lengthSquared;

        t = Math.max(0, Math.min(1, t));

        float closestX = a.x + t * dx;
        float closestY = a.y + t * dy;

        return Vector2.dst(px, py, closestX, closestY);
    }

    // ================= DRAW GAME =================

    private void drawGame() {

        shapes.begin(ShapeRenderer.ShapeType.Filled);

        shapes.setColor(0.22f, 0.43f, 0.22f, 1);
        shapes.rect(0, 0, WIDTH, HEIGHT);

        // Grid
        shapes.setColor(0.28f, 0.49f, 0.28f, 1);

        for (int x = 0; x < WIDTH; x += 50) {
            shapes.rectLine(x, 0, x, HEIGHT, 1);
        }

        for (int y = 0; y < HEIGHT; y += 50) {
            shapes.rectLine(0, y, WIDTH, y, 1);
        }

        // Path
        shapes.setColor(0.55f, 0.43f, 0.29f, 1);

        for (int i = 0; i < path.length - 1; i++) {
            shapes.rectLine(path[i], path[i + 1], 48);
        }

        for (Tower tower : towers) {
            tower.draw();
        }

        for (Enemy enemy : enemies) {
            enemy.draw();
        }

        for (Bullet bullet : bullets) {
            bullet.draw();
        }

        shapes.end();
    }

    // ================= UI =================

    private void drawUI() {

        batch.begin();

        font.setColor(Color.WHITE);

        font.draw(batch, "TOWER DEFENSE", 25, 680);
        font.draw(batch, "Money: $" + money, 300, 680);
        font.draw(batch, "Lives: " + lives, 470, 680);
        font.draw(batch, "Wave: " + wave, 620, 680);
        font.draw(batch, "Tower: $50", 760, 680);

        font.getData().setScale(1f);

        font.draw(batch, "LEFT CLICK: Place Tower", 25, 30);
        font.draw(batch, "Defeat enemies to earn money!", 25, 50);

        font.getData().setScale(1.2f);

        batch.end();
    }

    // ================= GAME OVER =================

    private void drawGameOver() {

        shapes.begin(ShapeRenderer.ShapeType.Filled);

        shapes.setColor(0, 0, 0, 0.75f);
        shapes.rect(0, 0, WIDTH, HEIGHT);

        shapes.end();

        batch.begin();

        font.setColor(Color.RED);
        font.getData().setScale(3);

        font.draw(batch, "GAME OVER", 350, 390);

        font.setColor(Color.WHITE);
        font.getData().setScale(1.5f);

        font.draw(batch, "You reached wave " + wave, 390, 330);
        font.draw(batch, "Press R to restart", 390, 285);

        font.getData().setScale(1.2f);

        batch.end();
    }

    // ================= RESTART =================

    private void restart() {

        money = 200;
        lives = 20;
        wave = 1;

        enemiesSpawned = 0;
        enemiesPerWave = 5;

        spawnTimer = 0;
        waveDelay = 0;

        enemies.clear();
        towers.clear();
        bullets.clear();

        gameOver = false;
    }

    // ================= DISPOSE =================

    @Override
    public void dispose() {

        shapes.dispose();
        batch.dispose();
        font.dispose();
    }
}
