import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.*;
import javax.swing.*;

class GameScreen extends JPanel {
    // 보드 크기 설정
    static final int BOARD_WIDTH = 480;
    static final int BOARD_HEIGHT = 600;

    // 아군 배치 영역의 좌표와 격자 크기
    static final int GRID_X = 80;
    static final int GRID_Y = 120;
    static final int GRID_COUNT = 4;
    static final int CELL_SIZE = 80;

    // 유닛 소환 비용
    private static final int SUMMON_COST = 5;

    // 유닛 강화 비용
    private static final int UPGRADE_COST = 5;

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

   // 몬스터 한 마리당 처치 보상
   private static final int KILL_REWARD = 1;

   // 몬스터 처치 시 골드 지급
   private final MonsterManager monsterManager =
    new MonsterManager(() -> addMoney(KILL_REWARD));

    // 유닛 매니저 객체
    private final UnitManager unitManager = new UnitManager(GRID_COUNT);

    // 드래그 중인 유닛 정보
    private int draggedCell = -1;
    private final Point dragCenter = new Point();

    // 우클릭으로 선택한 유닛의 칸 번호
    private int selectedCell = -1;

    // 유닛 강화 버튼
    private final JButton upgradeButton = new JButton();

    // 유닛 폐기 버튼
    private final JButton discardButton = new JButton();

    // 유닛 레벨 및 강화 결과 표시
    private final JLabel unitLabel =
        new JLabel("", SwingConstants.CENTER);

    // 1초 후 강화 결과 문구 제거
    private final Timer resultTimer =
        new Timer(1000, e -> refreshUnitMenu(""));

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

    // 0.2초마다 게임 상태 전송
    private final Timer stateTimer = 
        new Timer(200, e -> publishState());

    // 게임 화면과 분리하여 네트워크 전송 처리
    private final ThreadPoolExecutor sender = 
        new ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1),
            Thread.ofVirtual().factory(),
            new ThreadPoolExecutor.DiscardOldestPolicy()
        );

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
        
        // 유닛 강화 및 폐기 메뉴 초기화
        installUnitMenu(summonButton);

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
				draggedCell
			);

            repaint();
        });

        moveTimer.start();

        // 게임 상태 전송 시작
        if(client != null){
            stateTimer.start();
        }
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
            
            // 마지막 게임 상태 전송
            publishState();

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

    // 유닛 폐기 시 돌려받을 골드 계싼
    private int refund(int cell){
        int level = unitManager.getLevel(cell);

        return SUMMON_COST * level * 7 / 10;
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

    // 유닛 강화 및 폐기 메뉴 초기 설정
    private void installUnitMenu(JButton summonButton){
        resultTimer.setRepeats(false);

        //유닛 레벨 표시 설정
        unitLabel.setOpaque(true);
        unitLabel.setBackground(new Color(35, 35, 35));

        // 강화 및 폐기 버튼 설정
        for(JButton button : new JButton[]{upgradeButton, discardButton}){
            button.setMargin(new Insets(0,0,0,0));

            button.setFont(
                new Font("Dialog", Font.BOLD, 12)
            );

            add(button);
        }

        add(unitLabel);

        // 처음에는 메뉴 숨기기
        hideUnitMenu();

        // 강화 버튼 클릭 처리
        upgradeButton.addActionListener(e -> {
            if(gameOver) return;

            // 최대 레벨 또는 빈칸 검사
            if(unitManager.upgradeChance(selectedCell) == 0){
                return;
            }

            // 보유 골드 검사
            if(money < UPGRADE_COST){
                refreshUnitMenu("골드 부족");
                return;
            }

            money -= UPGRADE_COST;

            // 강화 성공 여부 확인
            boolean success = unitManager.upgrade(selectedCell);

            // 강화 결과 출력
            refreshUnitMenu(
                success ? "강화 성공" : "강화 실패"
            );
        });

        // 폐기 버튼 클릭 처리
        discardButton.addActionListener(e -> {
            if(gameOver) return;

            int gold = refund(selectedCell);

            if(!unitManager.discard(selectedCell)) return;

            hideUnitMenu();

            addMoney(gold);

            // 빈칸이 생겼으므로 소환 버튼 활성화
            summonButton.setEnabled(!unitManager.isFull());
        });
    }

    // 유닛 선택 해제 및 메뉴 숨기기
    private void hideUnitMenu(){
        resultTimer.stop();

        //선택한 칸 초기화
        selectedCell = -1;

        // 레벨과 버튼 숨기기
        unitLabel.setVisible(false);
        upgradeButton.setVisible(false);
        discardButton.setVisible(false);

        repaint();
    }

    // 선택한 유닛의 위치에 강화 및 폐기 메뉴 표시
    private void showUnitMenu(int cell){
        // 통일한 유닛을 다시 선택하거나 빈칸 클릭
        if(cell == selectedCell || !unitManager.hasUnit(cell)){
            hideUnitMenu();
            return;
        }

        selectedCell = cell;

        // 선택한 유닛의 중심 좌표 계산
        int x = GRID_X 
            + (cell % GRID_COUNT) * CELL_SIZE
            + CELL_SIZE / 2;

        int y = GRID_Y
            + (cell / GRID_COUNT) * CELL_SIZE
            + CELL_SIZE / 2;
        
        // 유닛 머리 위에 레벨 표시
        unitLabel.setBounds(
            x - 72, y - 54, 144, 20
        );

        // 유닛 오른쪽 아래에 강화 버튼 배치
        upgradeButton.setBounds(
            x + 36, y - 30, 80, 28
        );

        // 유닛 오른쪽 아래에 폐기 버튼 배치
        discardButton.setBounds(
            x + 35, y + 2, 80, 28
        );

        refreshUnitMenu("");

        unitLabel.setVisible(true);
        upgradeButton.setVisible(true);
        discardButton.setVisible(true);
    }

    // 유닛 레벨, 강화 확률, 폐기 및 결과 갱신
    private void refreshUnitMenu(String result){
        if(!unitManager.hasUnit(selectedCell)) return;

        int level = unitManager.getLevel(selectedCell);

        int chance = unitManager.upgradeChance(selectedCell);

        unitLabel.setText("Lv." + level + " " + result);

        // 결과에 따른 글자 색상 설정
        if(result.isEmpty()){
            unitLabel.setForeground(Color.WHITE);
        }else if(result.equals("강화 성공")){
            unitLabel.setForeground(Color.GREEN);
        }else{
            unitLabel.setForeground(Color.PINK);
        }

        // 강화 확률 표시
        if(chance == 0){
            upgradeButton.setText("최대 레벨");
            upgradeButton.setEnabled(false);
        }else {
            upgradeButton.setText("강화 "+ chance + "%");
            upgradeButton.setEnabled(true);
        }

        // 마우스를 올리면 강화 비용 표시
        upgradeButton.setToolTipText(
            "시도당 " + UPGRADE_COST +"골드"
        );

        // 폐기 시 환급되는 골드 표시
        discardButton.setText(
            "폐기 +" + refund(selectedCell)
        );

        // 기존 결과 표시 타이머 초기화
        resultTimer.stop();

        // 결과가 있는 경우 1초 후 제거
        if(!result.isEmpty()){
            resultTimer.restart();
        }

        repaint();
    }

    // 마우스로 유닛을 드래그하는 기능
    private void installUnitDrag() {
        MouseAdapter mouse = new MouseAdapter() {
            private int offsetX;
            private int offsetY;

            @Override
            public void mousePressed(MouseEvent e) {
                if (gameOver || draggedCell != -1) return;

                // 클릭한 칸의 번호 확인
                int cell = cellAt(e.getX(), e.getY());

                // 마우스 오른쪽 클릭 시 유닛 강화
                if(SwingUtilities.isRightMouseButton(e)){
                    showUnitMenu(cell);
                    return;
                }
                if (!SwingUtilities.isLeftMouseButton(e)) return;

                hideUnitMenu();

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
        // 게임 종료 시 유닛 선택 메뉴 제거
        hideUnitMenu();

        // 상태 전송 타이머 및 전송 작업 종료
        stateTimer.stop();
        sender.shutdown();

        if (waveTimer != null) {
            waveTimer.stop();
        }

        if (moveTimer != null) {
            moveTimer.stop();
        }

        monsterManager.stopSpawning();
    }

    // 현재 게임 상태를 서버로 전송
    private void publishState() {
        if(client == null || sender.isShutdown()) return;

        // 현재 게임 진행 상태
        String phase = gameOver ? "OUT"
                    : isResting ? "REST"
                    : isWaiting ? "WAIT"
                    : "PLAY";
        
        StringBuilder data = new StringBuilder();

        // 플레이어 기본 정보
        data.append(wave).append(',')
            .append(NextTime).append(',')
            .append(lives).append(',')
            .append(money).append(',')
            .append(phase);

        // 유닛과 몬스터 정보 추가
        unitManager.appendState(data);
        monsterManager.appendState(data);

        String state = data.toString();

        // 지나치게 긴 데이터는 전송하지 않음
        if(state.length() <= 8192){
            sender.execute(() -> client.sendGameState(state));
        }
    }
}
