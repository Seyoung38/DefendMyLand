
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
    private static final int ANIMATION_DELAY = 4;
    private static final int[] BOUNCE = {0, -1, -2, -1};
    private final Runnable onKill;

    // 몬스터 처치 시 실행할 동작
    MonsterManager(Runnable onKill) {
        this.onKill = onKill;
    }

    // 몬스터가 이동할 경로
    private static final Point[] PATH = {
        new Point(40, 80),
        new Point(440, 80),
        new Point(440, 480),
        new Point(40, 480)
    };

    // 몬스터 종류와 스프라이트 이미지 정보
    private enum MonsterType {

        SLIME("assets/monsters/A_small_emerald_green_sl-Idle.png", 64, 9),
        ORC("assets/monsters/A_stocky_green_orc_raide-Idle.png", 88, 8);

        final Image image;      // 몬스터 스프라이트 이미지
        final int frameSize;    // 프레임 한 칸의 크기
        final int frameCount;   // Idle 애니메이션의 전체 프레임 수

        MonsterType(String imagePath, int frameSize, int frameCount) {
            this.image = new ImageIcon(imagePath).getImage();
            this.frameSize = frameSize;
            this.frameCount = frameCount;
        }
    }

    // 몬스터 한 마리의 정보
    static final class Monster {

        final MonsterType type;
        final int maxHp;

        private int currentHp;
        int x = PATH[0].x;
        int y = PATH[0].y;
        int nextCorner = 1;
        int animationFrame = 0;
        int animationTick = 0;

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

            updateAnimation();
        }

        // 애니메이션 프레임 업데이트
        void updateAnimation() {

            animationTick++;

            if (animationTick >= ANIMATION_DELAY) {
                animationTick = 0;
                animationFrame = (animationFrame + 1) % type.frameCount;
            }

        }

        // 몬스터 이미지와 체력바 그리기
        void draw(Graphics g) {
            int left = x - MONSTER_SIZE / 2;
            int top = y - MONSTER_SIZE / 2;

            //원본 스프라이트에서 가져올 프레임의 좌표
            int srcX;
            int srcY;

            int bounce = 0;
            boolean flip = false;

            //현재 이동 방향에 맞는 이미지 선택
            switch (nextCorner) {
                case 1: //오른쪽
                    srcX = animationFrame * type.frameSize;
                    srcY = type.frameSize;
                    break;
                case 2: //아래
                    srcX = 0;
                    srcY = 0;
                    bounce = BOUNCE[animationFrame % BOUNCE.length];
                    break;
                case 3: //왼쪽
                    srcX = animationFrame * type.frameSize;
                    srcY = type.frameSize;
                    flip = true; //왼쪽 이동 시 이미지 좌우 반전
                    break;
                default: //위쪽
                    srcX = 4 * type.frameSize;
                    srcY = 0;
                    bounce = BOUNCE[animationFrame % BOUNCE.length];
                    break;
            }

            //이동 방향에 따라 이미지 좌우 반전
            int drawLeft = flip ? left + MONSTER_SIZE : left;
            int drawRight = flip ? left : left + MONSTER_SIZE;

            g.drawImage(
                    type.image,
                    drawLeft,
                    top + bounce,
                    drawRight,
                    top + MONSTER_SIZE + bounce,
                    srcX,
                    srcY,
                    srcX + type.frameSize,
                    srcY + type.frameSize,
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

    //공격 범위 내에서 가장 가까운 몬스터의 좌표 반환
    Monster findNearestMonster(int unitX, int unitY, int range) {

        Monster nearest = null;
        int minDistance = range * range;

        for (Monster monster : monsters) {
            //이미 처치된 몬스터는 제외
            if (monster.currentHp <= 0) {
                continue;
            }

            //유닛과 몬서트 사이의 좌표 차이
            int dx = monster.x - unitX;
            int dy = monster.y - unitY;

            //유닛과 몬스터 사이의 거리 제곱
            int distance = dx * dx + dy * dy;

            // 공격 범위 안에서 가장 가까운 몬스터 선택
            if (distance <= minDistance) {
                minDistance = distance;
                nearest = monster;
            }
        }

        return nearest;
    }

    //지정된 몬스터에게 피해 적용
    void applyDamage(Monster target, int damage){
        if(target == null || damage <= 0){
            return;
        }
        if(!monsters.contains(target)) return;

        // 공격력만큼 체력 감소
        target.currentHp = Math.max(0, target.currentHp - damage);

        //체력 0이 되면 몬스터 제거
        if(target.currentHp <= 0 && monsters.remove(target)) {
            onKill.run();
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

    // 현재 존재하는 모든 몬스터 정보를 문자열에 추가
    void appendState(StringBuilder data){
        for(Monster monster : monsters){
            data.append(";M,")
                .append(monster.type).append(',')
                .append(monster.x).append(',')
                .append(monster.y).append(',')
                .append(monster.currentHp).append(',')
                .append(monster.maxHp).append(',')
                .append(monster.nextCorner).append(',')
                .append(monster.animationFrame);
        }
    }

    // 상대방 몬스터 정보를 미리보기용 객체로 복원
    static Monster readMonster(String[] data){
        Monster monster = new Monster(
            MonsterType.valueOf(data[1]),
            Integer.parseInt(data[5])
        );

        monster.x = Integer.parseInt(data[2]);
        monster.y = Integer.parseInt(data[3]);
        monster.currentHp = Integer.parseInt(data[4]);
        monster.nextCorner = Integer.parseInt(data[6]);
        monster.animationFrame = Integer.parseInt(data[7]);

        // 잘못된 몬슽 정보 검사
        if(monster.currentHp <= 0 ||
            monster.currentHp > monster.maxHp ||
            monster.animationFrame < 0 ||
            monster.animationFrame >= monster.type.frameCount ||
            monster.x < 0 || monster.x > 480 ||
            monster.y < 0 || monster.y > 600 ||
            monster.nextCorner < 0 || monster.nextCorner > 3){
         
            throw new IllegalArgumentException();
        }

        return monster;
    }
}
