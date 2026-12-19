
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

class GameScreen extends JPanel {
    // 보드 크기 설정
    static final int BOARD_WIDTH = 480;
    static final int BOARD_HEIGHT = 600;

    // 아군 배치 영역의 좌표와 격자 크기
    private static final int GRID_X = 80;
    private static final int GRID_Y = 120;
    private static final int GRID_COUNT = 4;
    private static final int CELL_SIZE = 80;

    // 유닛 소환 비용
    private static final int SUMMON_COST = 5;

    // 웨이브와 타이머 변수
    private int wave = 1;
    private int NextTime = 30;

    // 시작 돈과 라이프
    private int money = 30;
    private int lives = 30;

    // 게임 종료 여부
    private boolean gameOver = false;

    // 타이머 이미지
    private Image timerImage;

    // 타이머 객체
    private Timer waveTimer;

    // 몬스터 매니저 객체
    private final MonsterManager monsterManager = new MonsterManager();

    // 유닛 매니저 객체
    private final UnitManager unitManager = new UnitManager(GRID_COUNT);

    // 드래그 중인 유닛 정보
    private int draggedCell = -1;
    private final Point dragCenter = new Point();

    // 몬스터 이동 타이머
    private final Timer moveTimer;
    // 현재 휴식 시간인지 확인
    private boolean isResting = false;

    // 다른 플레이어를 기다리는 상태인지 확인
    private boolean isWaiting = false;

    // 현재 웨이브가 종료되었는지 확인
    private boolean waveCleared = false;

    // 서버 통신 객체
    private GameClient client;

    // 다음 웨이브에 추가될 몬스터 수
    private int plusMonsters = 0;

    // 최종 순위 대기 상태인지 확인
    private boolean rankWaiting = false;

    // 결과 기다리기 버튼
    private JButton btnRankWaiting;

    // 공격 비용
    private static final int AttackCsost = 10;

    // 공격 버튼
    private JButton btnAttack;

    // [수정] 기본 생성자
    public GameScreen() {
        this(null);
    }

    public GameScreen(GameClient client) {
        this.client = client;
        setPreferredSize(new Dimension(BOARD_WIDTH, BOARD_HEIGHT));
        setLayout(null);

        // 보드 하단에 유닛 소환 버튼 배치
        int buttonWidth = 120;
        int buttonHeight = 36;

        JButton summonButton = new JButton("유닛 소환 (5)");
        summonButton.setBounds(65, 542, buttonWidth, buttonHeight);
        
        // 돈이 충분하고 빈칸이 있을 때 유닛 소환
        summonButton.addActionListener(e -> {
            if (gameOver) return;

            if (money < SUMMON_COST) {
                JOptionPane.showMessageDialog(this, "돈이 부족합니다.");
                return;
            }

            if (unitManager.isFull()) {
                JOptionPane.showMessageDialog(this, "유닛을 배치할 공간이 없습니다.");
                return;
            }

            money -= SUMMON_COST;
            unitManager.summon();

            summonButton.setEnabled(!unitManager.isFull());
            repaint();
        });

        add(summonButton);
            // 게임 오버 후 결과 기다리기 버튼
            btnRankWaiting = new JButton("결과 기다리기");

            btnRankWaiting.setBounds(160, 350, 160, 40);
            btnRankWaiting.setVisible(false);

            btnRankWaiting.addActionListener(e -> {

            if (!gameOver || rankWaiting) {
                return;
            }

            rankWaiting = true;

            // [추가] 서버에 게임 결과 대기 요청
            if (client != null) {
                client.sendLeaveGame();
            }

            btnRankWaiting.setEnabled(false);

            repaint();
        });

        // 공격 버튼 생성
        btnAttack = new JButton("공격 (10)");
        btnAttack.setBounds(285, 542, buttonWidth, buttonHeight);

        // 휴식 시간 전에는 공격할 수 없도록 비활성화
        btnAttack.setEnabled(false);

        btnAttack.addActionListener(e -> {

            if (gameOver || !isResting) {
                return;
            }

            if (money < AttackCsost) {
                JOptionPane.showMessageDialog(this, "돈이 부족합니다.");
                return;
            }

            if (client == null) {
                return;
            }

            // [추가] 공격 비용 차감
            money -= AttackCsost;

            // [추가] 서버에 공격 요청
            client.send("/attack");

            repaint();
        });

        add(btnAttack);

        add(btnRankWaiting);
        installUnitDrag();

        // 타이머 이미지 불러오기
        ImageIcon icon = new ImageIcon("assets/StopWatch.png");
        timerImage = icon.getImage();

        // 게임 시작 시 첫 번째 웨이브 시작
        monsterManager.startWave(wave);

        // 1초마다 남은 시간 감소
        waveTimer = new Timer(1000, e -> {
            if (gameOver || isWaiting) return;
            NextTime--;

        if (NextTime <= 0) {
            if (isResting) {
                // 휴식 시간 종료
                waveTimer.stop();
            } else {
                finishWave();
            }
        }
            repaint();
        });

        waveTimer.start();

        // 25ms마다 몬스터 이동
        moveTimer = new Timer(25, e -> {
            if (gameOver) return;
			
			//몬스터 이동
            monsterManager.moveMonsters();

			//유닛 공격 상태 및 애니메이션 갱신
			unitManager.updateUnits(
				monsterManager,
				GRID_X,
				GRID_Y,
				CELL_SIZE,
				draggedCell,
                () -> addMoney(1)
			);

            // [추가] 모든 몬스터가 처치되었으면 조기 웨이브 종료
            if (!isWaiting && !isResting &&
                monsterManager.getTotalMonsterCount() == 0) {
                finishWave();
            }
            repaint();
        });

        moveTimer.start();
    }

    // 웨이브 종료 처리
    // [수정] 웨이브 종료 처리
    private void finishWave() {
        if (gameOver || isWaiting || isResting) return;

        int remainingMonsters = monsterManager.getTotalMonsterCount();

        // 남은 몬스터 수만큼 라이프 감소
        lives = Math.max(0, lives - remainingMonsters);

        // 남아 있는 몬스터 제거
        monsterManager.removeAllMonsters();

        // 라이프가 0이면 게임 종료
        if (lives <= 0) {
            gameOver = true;

            // 드래그 중인 유닛 선택 해제
            draggedCell = -1;

            stopGame();

            // 서버에 게임 오버 전달
            if (client != null) {
                client.sendGameOver();

                // 게임 결과 대기 버튼 표시
                btnRankWaiting.setVisible(true);
            }

            repaint();
            return;
        }

        // 다음 웨이브 대기
         waveCleared = true;
        isWaiting = true;

        waveTimer.stop();
        moveTimer.stop();

        // 서버에 웨이브 종료 통보
        client.sendWaveClear();

        repaint();
    }

    // 휴식 시작
    private void startRest() {
        if (gameOver) return;

        isWaiting = false;
        isResting = true;

        NextTime = 10;
        
        btnAttack.setEnabled(true);

        moveTimer.stop();
        monsterManager.stopSpawning();

        waveTimer.start();

        repaint();
    }

    // 다음 웨이브 시작
    private void startNextWave() {
        if (gameOver) return;

        wave++;

        NextTime = 30;

        isResting = false;
        isWaiting = false;
        waveCleared = false;

        btnAttack.setEnabled(false);

        monsterManager.startWave(wave, plusMonsters);

        plusMonsters = 0;

        waveTimer.start();
        moveTimer.start();

        repaint();
    }

    //  서버 메시지 수신 처리
    public void receiveServerMessage(String message) {

        if (message.equals("/waiting")) {
            isWaiting = true;

            waveTimer.stop();
            moveTimer.stop();

            repaint();
        }

        else if (message.equals("/rest")) {
            startRest();
        }

        else if (message.startsWith("/summon ")) {
            try {
                int count = Integer.parseInt(message.substring(8).trim());
                plusMonsters += count;

            } catch (NumberFormatException e) {
                System.out.println("추가 몬스터 수신 오류: " + message);
            }
        }
        // [추가] 공격 실패 시 차감한 비용 반환
        else if (message.equals("/attack_failed")) {

            money += AttackCsost;

            JOptionPane.showMessageDialog(
                this,
                "공격할 대상이 없습니다.\n공격 비용이 반환되었습니다."
            );

        repaint();
    }
        else if (message.equals("/next_wave")) {
            startNextWave();
        }
    }

    // 다른 클래스에서 돈을 추가할 때 사용하는 함수
    public void addMoney(int amount) {
        if (amount > 0 && !gameOver) {
            money += amount;
            repaint();
        }
    }

    // 현재 돈 반환
    public int getMoney() {
        return money;
    }

    // 현재 라이프 반환
    public int getLives() {
        return lives;
    }

    // 마우스 좌표를 0~15번 칸 번호로 변환
    // 격자 밖이면 -1 반환
    private int cellAt(int x, int y) {
        int dx = x - GRID_X;
        int dy = y - GRID_Y;
        int size = GRID_COUNT * CELL_SIZE;

        if (dx < 0 || dy < 0 || dx >= size || dy >= size) {
            return -1;
        }

        int row = dy / CELL_SIZE;
        int col = dx / CELL_SIZE;

        return row * GRID_COUNT + col;
    }

    // 마우스로 유닛을 드래그하는 기능
    private void installUnitDrag() {
        MouseAdapter mouse = new MouseAdapter() {
            private int offsetX;
            private int offsetY;

            @Override
            public void mousePressed(MouseEvent e) {
                if (gameOver) return;
                if (!SwingUtilities.isLeftMouseButton(e)) return;

                int cell = cellAt(e.getX(), e.getY());

                if (!unitManager.hasUnit(cell)) return;

                draggedCell = cell;

				unitManager.cancelAttack(cell);

                dragCenter.setLocation(
                    GRID_X + (cell % GRID_COUNT) * CELL_SIZE + CELL_SIZE / 2,
                    GRID_Y + (cell / GRID_COUNT) * CELL_SIZE + CELL_SIZE / 2
                );

                // 유닛을 잡은 위치와 중심 좌표의 차이 저장
                offsetX = dragCenter.x - e.getX();
                offsetY = dragCenter.y - e.getY();

                repaint();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (draggedCell == -1) return;

                // 마우스 위치에 맞춰 유닛 이동
                dragCenter.setLocation(
                    e.getX() + offsetX,
                    e.getY() + offsetY
                );

                repaint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) return;
                if (draggedCell == -1) return;

                int targetCell = cellAt(e.getX(), e.getY());

                // 도착 칸이 비어 있으면 유닛 이동
                unitManager.moveUnit(draggedCell, targetCell);

                draggedCell = -1;
                repaint();
            }
        };

        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    // 전체 보드 배경 그리기
    static void drawBoardBackground(Graphics g) {
        // 몬스터 이동 경로
        g.setColor(new Color(139, 90, 43));
        g.fillRect(0, 40, 480, 480);

        // 아군 배치 영역
        int gridSize = GRID_COUNT * CELL_SIZE;

        g.setColor(new Color(144, 190, 110));
        g.fillRect(GRID_X, GRID_Y, gridSize, gridSize);

        // 격자 선 그리기
        g.setColor(new Color(95, 140, 78));

        for (int i = 1; i < GRID_COUNT; i++) {
            int x = GRID_X + i * CELL_SIZE;
            int y = GRID_Y + i * CELL_SIZE;

            g.drawLine(x, GRID_Y, x, GRID_Y + gridSize - 1);
            g.drawLine(GRID_X, y, GRID_X + gridSize - 1, y);
        }
    }

    // 화면 그리기
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        drawBoardBackground(g);

		//드래그 중인 유닛의 공격 범위 표시
		if(draggedCell != -1){
			unitManager.drawAttackRange(
				g,
				draggedCell,
				dragCenter.x,
				dragCenter.y
			);
		}

        // 유닛과 몬스터 그리기
        unitManager.drawUnits(g, GRID_X, GRID_Y, CELL_SIZE, draggedCell);
        monsterManager.drawMonsters(g);

        // 상단 상태 표시줄
        g.setColor(new Color(45, 45, 45));
        g.fillRect(0, 0, BOARD_WIDTH, 40);

        g.setFont(new Font("Arial", Font.BOLD, 16));

        // 웨이브 표시
        g.setColor(Color.WHITE);
        g.drawString("Wave: " + wave, 10, 25);

        // 라이프 표시
        g.setColor(new Color(255, 85, 85));
        g.drawString("Lives: " + lives, 125, 25);

        // 돈 표시
        g.setColor(new Color(255, 215, 0));
        g.drawString("Money: " + money, 245, 25);

        // 시간 표시
        g.setColor(Color.WHITE);
        g.drawImage(timerImage, 365, 4, 32, 32, this);
        g.drawString(": " + NextTime, 405, 25);

        // 드래그 중인 유닛을 마우스 위치에 그리기
        if (draggedCell != -1) {
            unitManager.drawUnit(
                g,
                draggedCell,
                dragCenter.x,
                dragCenter.y
            );
        }

        // 게임 오버 화면
        if (gameOver) {
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRect(0, 40, BOARD_WIDTH, 480);

            g.setColor(Color.WHITE);
            g.setFont(new Font("Arial", Font.BOLD, 36));
            g.drawString("GAME OVER", 125, 270);

            g.setFont(new Font("Arial", Font.PLAIN, 18));
            g.drawString("최종 Wave: " + wave, 180, 310);

            // 순위 대기 상태 안내
            if (rankWaiting) {
                g.setFont(new Font("맑은 고딕", Font.BOLD, 16));
                g.drawString("최종 순위를 기다리는 중입니다.", 105, 430);
            }
        }
    }

    // 게임 타이머와 몬스터 생성을 중지
    public void stopGame() {
        if (waveTimer != null) {
            waveTimer.stop();
        }

        if (moveTimer != null) {
            moveTimer.stop();
        }

        monsterManager.stopSpawning();
    }
}
