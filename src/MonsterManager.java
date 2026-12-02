import java.awt.*;
import java.util.ArrayList;
import javax.swing.*;

public class MonsterManager {
   //한 웨이브에서 생성할 슬라임과 오크의 총 개수
   private static final int MONSTER_PER_WAVE = 15;

   //1웨이브에서 생성되는 몬스터의 체력
   private static final int BASE_HP = 5;

   //첫 몬스터가 나온 뒤 다음 몬스터가 생성되기까지의 시간(ms)
    private static final int SPAWN_INTERVAL_MS = 500;

    //이동 타이머가 한 번 실행될 때 몬스터가 이동하는 거리(px)
    private static final int MOVE_SPEED = 2;

    //화면에 그릴 몬스터 이미지의 가로,세로 크기(px)
    private static final int MONSTER_SIZE = 64;

    // 체력바의 가로 크기(px)
    private static final int HP_BAR_WIDTH = 32;

    // 체력바의 세로 크기(px)
    private static final int HP_BAR_HEIGHT = 5;

    // 몬스터 이미지와 체력바 사이의 간격(px)
    private static final int HP_BAR_GAP = -3;

    //몬스터가 차례로 지나는 모서리 좌표, 첫 좌표가 스폰 지점
    private static final Point[] PATH ={
        new Point(40,80),
        new Point(440, 80),
        new Point(440,480),
        new Point(40,480)
    };

    //몬스터 종류별 이미지와 원본 프레임 크기를 보관한다
    private enum MonsterType {
        SLIME("assets/monsters/A_small_emerald_green_sl-Idle.png",64),
        ORC("assets/monsters/A_stocky_green_orc_raide-Idle.png",88);

        //같은 종류의 몬스터들이 함께 사용하는 스프라이트 시트
        final Image image;

        //원본 시트에서 프레임 하나를 잘라낼 가로,세로 크기(px)
        final int frameSize;

        //해당 종류의 이미지를 한 번 불러오고 프레임 크기를 저장한다.
        MonsterType(String imagePath, int frameSize) {
            this.image = new ImageIcon(imagePath).getImage();
            this.frameSize = frameSize;
        }
    }

    //몬스터 한 마리의 종류, 현재 위치, 이동 목적지를 관리하는 클래스
    private static class Monster{
        final MonsterType type;

        //생성 시 결정되는 최대 체력
        final int maxHp;

        //공격을 받으면 감소하는 현재 체력
        int currentHp;

        //스폰 지점 설정
        int x = PATH[0].x;
        int y = PATH[0].y;

        //다음 목적지 좌표의 인덱스
        int nextCorner = 1;

        //몬스터종류와 최대 체려을 지정하고 현재 체력을 가득 채운다
        Monster(MonsterType type, int maxHp) {
            this.type = type;
            this.maxHp = maxHp;
            this.currentHp = maxHp;
        }
        

        //다음 모서리로 이동하고, 도착하면 그 다음 모서리를 목적지로 정함
        void move(){
            Point target = PATH[nextCorner];
            int dx = target.x - x;
            int dy = target.y - y;

            //모서리까지 남은 거리가 짧으면 그 거리만큼만 이동한다
            x += Integer.signum(dx) * Math.min(MOVE_SPEED, Math.abs(dx));
            y += Integer.signum(dy) * Math.min(MOVE_SPEED, Math.abs(dy));

            if(x == target.x && y == target.y) {
                //마지막 모서리까지 남은 거리가 짧으면 그 거리만큼만 이동
                nextCorner = (nextCorner + 1) % PATH.length;
            }
        }

        //스프라이트 시트의 첫 프레임을 몬스터의 현재 위치에 그린다
        void draw(Graphics g) {
            int left = x - MONSTER_SIZE / 2;
            int top = y - MONSTER_SIZE / 2;

            g.drawImage(type.image, left, top, left + MONSTER_SIZE,
                top + MONSTER_SIZE, 0, 0, type.frameSize, type.frameSize, null);

            //몬스터 이미지 위쪽 중앙에 체력바를 배치한다
            int barX = x - HP_BAR_WIDTH / 2;
            int barY = top - HP_BAR_HEIGHT - HP_BAR_GAP;

            //현재 체력 비율을 0~1로 제한하고 초록색 영역의 너비를 계산한다
            double hpRatio = Math.max(0.0,Math.min(1.0,(double)currentHp/maxHp));
            int filledWidth = (int) Math.round(HP_BAR_WIDTH * hpRatio);

            //체력바를 그린 후 복원할 기준 색상
            Color previousColor = g.getColor();

            //체력이 줄어들면 드러나는 배경
            g.setColor(Color.DARK_GRAY);
            g.fillRect(barX, barY, HP_BAR_WIDTH, HP_BAR_HEIGHT);

            // 남은 체력
            g.setColor(new Color(60, 210, 80));
            g.fillRect(barX, barY, filledWidth, HP_BAR_HEIGHT);

            // 체력바 테두리
            g.setColor(Color.BLACK);
            g.drawRect(barX, barY, HP_BAR_WIDTH, HP_BAR_HEIGHT);

            g.setColor(previousColor);
        }
    }

    //이전 웨이브를 포함해 현재 살아 있는 모든 몬스터
    private final ArrayList<Monster> monsters = new ArrayList<>();

    //0.5초 마다 이번 웨이브의 다음 몬스터를 생성하는 타이머
     private final Timer spawnTimer =
        new Timer(SPAWN_INTERVAL_MS, e -> spawnNextMonster());

    //이번 웨이브에서 앞으로 더 생성해야 할 몬스터 수
    private int remainingToSpawn;

    //이번 웨이브에서 새로 생성할 몬스터에게 저용할 체력
    private int spawnHp;

    //다음 생성 차례에 사용할 몬스터 종류
    private MonsterType nextType;

    // 1웨이브부터 지정한 웨이브까지의 증가량을 누적해 체력을 계산한다.
    private int calculateHp(int wave) {
        int hp = BASE_HP;

        for (int stage = 2; stage <= wave; stage++) {
            hp += (stage / 10) + 1;
        }

        return hp;
    }

    //새 웨이브의 첫 몬스터를 즉시 생성하고 나머지 몬스터의 생성 타이머를 시작한다
    public void startWave(int wave) {
        spawnHp = calculateHp(wave);
        remainingToSpawn = MONSTER_PER_WAVE;
        nextType = (wave % 2 == 1) ? MonsterType.SLIME : MonsterType.ORC;

        spawnNextMonster();
        spawnTimer.restart();
    }

    // 몬스터 한 마리를 추가하고 다음 종류를 바꾼다. 15마리가 모두 나오면 생성을 멈춘다.
    private void spawnNextMonster() {
        monsters.add(new Monster(nextType,spawnHp));
        nextType = (nextType == MonsterType.SLIME)
            ? MonsterType.ORC : MonsterType.SLIME;

        remainingToSpawn--;
        if (remainingToSpawn == 0) {
            spawnTimer.stop();
        }
    }

    // 살아 있는 모든 몬스터를 각자의 다음 모서리 쪽으로 한 번씩 이동시킨다.
    public void moveMonsters() {
        for (Monster monster : monsters) {
            monster.move();
        }
    }

    // 살아 있는 모든 몬스터를 각자의 현재 위치에 그린다.
    public void drawMonsters(Graphics g) {
        for (Monster monster : monsters) {
            monster.draw(g);
        }
    }
    
    //로비로 이동시 흐르던 타이머를 멈춤
    public void stopSpawning() {
        spawnTimer.stop();
    }
}
