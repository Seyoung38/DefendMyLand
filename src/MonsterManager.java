
import java.awt.*;
import java.util.ArrayList;
import javax.swing.*;

public class MonsterManager {
    private static final int MONSTER_PER_WAVE = 15;
    private static final int BASE_HP = 5;
    private static final int SPAWN_INTERVAL_MS = 500;
    private static final int MOVE_SPEED = 2;
    private static final int MONSTER_SIZE = 64;
    private static final int HP_BAR_WIDTH = 32;
    private static final int HP_BAR_HEIGHT = 5;
    private static final int HP_BAR_GAP = -3;

    // 몬스터가 이동할 경로
    private static final Point[] PATH = {
        new Point(40, 80),
        new Point(440, 80),
        new Point(440, 480),
        new Point(40, 480)
    };

    // 몬스터 종류와 이미지
    private enum MonsterType {
        SLIME("assets/monsters/A_small_emerald_green_sl-Idle.png", 64),
        ORC("assets/monsters/A_stocky_green_orc_raide-Idle.png", 88);

        final Image image;
        final int frameSize;

        MonsterType(String imagePath, int frameSize) {
            this.image = new ImageIcon(imagePath).getImage();
            this.frameSize = frameSize;
        }
    }

    // 몬스터 한 마리의 정보
    private static class Monster {
        final MonsterType type;
        final int maxHp;

        int currentHp;
        int x = PATH[0].x;
        int y = PATH[0].y;
        int nextCorner = 1;

        Monster(MonsterType type, int maxHp) {
            this.type = type;
            this.maxHp = maxHp;
            this.currentHp = maxHp;
        }

        // 다음 경로 지점까지 이동
        void move() {
            Point target = PATH[nextCorner];

            int dx = target.x - x;
            int dy = target.y - y;

            x += Integer.signum(dx) * Math.min(MOVE_SPEED, Math.abs(dx));
            y += Integer.signum(dy) * Math.min(MOVE_SPEED, Math.abs(dy));

            // 목표 지점에 도착하면 다음 경로로 변경
            if (x == target.x && y == target.y) {
                nextCorner = (nextCorner + 1) % PATH.length;
            }
        }

        // 몬스터 이미지와 체력바 그리기
        void draw(Graphics g) {
            int left = x - MONSTER_SIZE / 2;
            int top = y - MONSTER_SIZE / 2;

            g.drawImage(
                type.image,
                left,
                top,
                left + MONSTER_SIZE,
                top + MONSTER_SIZE,
                0,
                0,
                type.frameSize,
                type.frameSize,
                null
            );

            int barX = x - HP_BAR_WIDTH / 2;
            int barY = top - HP_BAR_HEIGHT - HP_BAR_GAP;

            // 현재 체력에 따라 체력바 길이 계산
            double hpRatio = Math.max(
                0.0,
                Math.min(1.0, (double) currentHp / maxHp)
            );

            int filledWidth = (int) Math.round(HP_BAR_WIDTH * hpRatio);

            Color previousColor = g.getColor();

            g.setColor(Color.DARK_GRAY);
            g.fillRect(barX, barY, HP_BAR_WIDTH, HP_BAR_HEIGHT);

            g.setColor(new Color(60, 210, 80));
            g.fillRect(barX, barY, filledWidth, HP_BAR_HEIGHT);

            g.setColor(Color.BLACK);
            g.drawRect(barX, barY, HP_BAR_WIDTH, HP_BAR_HEIGHT);

            g.setColor(previousColor);
        }
    }

    private final ArrayList<Monster> monsters = new ArrayList<>();

    // 일정 시간마다 몬스터 생성
    private final Timer spawnTimer =                                                
        new Timer(SPAWN_INTERVAL_MS, e -> spawnNextMonster());

    private int remainingToSpawn;
    private int spawnHp;
    private MonsterType nextType;

    // 웨이브에 따라 몬스터 체력 증가
    private int calculateHp(int wave) {
        int hp = BASE_HP;

        for (int stage = 2; stage <= wave; stage++) {
            hp += (stage / 10) + 1;
        }

        return hp;
    }

    public void startWave(int wave) {
        startWave(wave, 0);
    }

    // 새로운 웨이브 시작
    public void startWave(int wave, int extraMonsters) {
        spawnTimer.stop();
        spawnHp = calculateHp(wave);
        remainingToSpawn = MONSTER_PER_WAVE + Math.max(0, extraMonsters);

        // 홀수 웨이브는 슬라임부터, 짝수 웨이브는 오크부터 생성
        nextType = (wave % 2 == 1)
            ? MonsterType.SLIME
            : MonsterType.ORC;

        spawnNextMonster();
        spawnTimer.restart();
    }

    // 몬스터 한 마리 생성
    private void spawnNextMonster() {
        if (remainingToSpawn <= 0) {
            spawnTimer.stop();
            return;
        }

        monsters.add(new Monster(nextType, spawnHp));

        // 다음 몬스터 종류 변경
        nextType = (nextType == MonsterType.SLIME)
            ? MonsterType.ORC
            : MonsterType.SLIME;

        remainingToSpawn--;

        if (remainingToSpawn == 0) {
            spawnTimer.stop();
        }
    }

    // 모든 몬스터 이동
    public void moveMonsters() {
        for (Monster monster : monsters) {
            monster.move();
        }
    }

    // 화면에 모든 몬스터 그리기
    public void drawMonsters(Graphics g) {
        for (Monster monster : monsters) {
            monster.draw(g);
        }
    }

    // 현재 화면에 남아 있는 몬스터 수 반환
    public int getMonsterCount() {
        return monsters.size();
    }

    // 화면에 남은 몬스터 + 아직 생성되지 않은 몬스터 수 반환
    public int getTotalMonsterCount() {
        return monsters.size() + remainingToSpawn;
    }

    // 웨이브 종료 시 남은 몬스터 전체 제거
    public void removeAllMonsters() {
        spawnTimer.stop();
        remainingToSpawn = 0;
        monsters.clear();
    }

    // 몬스터 생성 중지
    public void stopSpawning() {
        spawnTimer.stop();
    }
}
