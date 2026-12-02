import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

class GameScreen extends JPanel{
	//보드 크기 설정
	static final int BOARD_WIDTH = 480;
	static final int BOARD_HEIGHT = 600;
	
	// 아군 배치 영역의 왼쪽 위 좌표와 격자 크기
	private static final int GRID_X = 80;
	private static final int GRID_Y = 120;
	private static final int GRID_COUNT = 4;    // 가로 4칸, 세로 4칸
	private static final int CELL_SIZE = 80;    // 한 칸의 가로·세로 길이
	
	//웨이브와 타이머 변수
	private int wave = 1;
	private int NextTime = 30;

	//타이머 이미지
	private Image timerImage;

	//타이머 객체
	private Timer waveTimer;

	//몬스터 매니저 객체
	private final MonsterManager monsterManager = new MonsterManager();
	
	//유닛 매니저
	private final UnitManager unitManager = new UnitManager(GRID_COUNT);
	
	private int draggedCell = -1;  // -1이면 잡고 있는 유닛이 없다.
	private final Point dragCenter = new Point();
	
	private final Timer moveTimer;
	

	public GameScreen() {
		setPreferredSize(new Dimension(BOARD_WIDTH, BOARD_HEIGHT));
		setLayout(null);

		// 보드 하단 80픽셀 공간의 가운데에 소환 버튼을 배치한다.
		int buttonWidth = 120;
		int buttonHeight = 36;
		JButton summonButton = new JButton("유닛 소환");
		summonButton.setBounds(
		    (BOARD_WIDTH - buttonWidth) / 2,
		    520 + (BOARD_HEIGHT - 520 - buttonHeight) / 2,
		    buttonWidth,
		    buttonHeight
		);
		
		summonButton.addActionListener(e -> {
		    unitManager.summon();
		    summonButton.setEnabled(!unitManager.isFull());
		    repaint();
		});
		
		add(summonButton);
		installUnitDrag();

		ImageIcon icon = new ImageIcon("assets/StopWatch.png");
		timerImage = icon.getImage();

		//게임이 열리면 1웨이브의 첫 몬스터가 바로 나옴
		monsterManager.startWave(wave);

		//웨이브 타이머 설정
		waveTimer = new Timer(1000, e -> {
			NextTime--;
			
			if(NextTime <= 0) {
				wave++;
				NextTime = 30;
				
				 monsterManager.startWave(wave);
			}

			repaint();
		});
		waveTimer.start();

		moveTimer = new Timer(25, e -> {
		    monsterManager.moveMonsters();
		    repaint();
		});
		
		moveTimer.start();
	}
	
	//마우스 좌표를 0~15번 칸 번호를 변환. 격자 밖이며 -1
	private int cellAt(int x, int y ) {
		int dx = x - GRID_X;
		int dy = y - GRID_Y;
		int size = GRID_COUNT * CELL_SIZE;
		
		if(dx < 0 || dy < 0 || dx >= size || dy >= size) return -1;
		
		int row = dy / CELL_SIZE;
		int col = dx / CELL_SIZE;
		return row * GRID_COUNT + col;
	}
	
	private void installUnitDrag() {
	    MouseAdapter mouse = new MouseAdapter() {
	        private int offsetX;
	        private int offsetY;

	        @Override
	        public void mousePressed(MouseEvent e) {
	            if (!SwingUtilities.isLeftMouseButton(e)) return;

	            int cell = cellAt(e.getX(), e.getY());
	            if (!unitManager.hasUnit(cell)) return;

	            draggedCell = cell;
	            dragCenter.setLocation(
	                    GRID_X + (cell % GRID_COUNT) * CELL_SIZE + CELL_SIZE / 2,
	                    GRID_Y + (cell / GRID_COUNT) * CELL_SIZE + CELL_SIZE / 2);

	            // 유닛 가장자리를 잡아도 그림이 갑자기 커서 중앙으로 튀지 않게 한다.
	            offsetX = dragCenter.x - e.getX();
	            offsetY = dragCenter.y - e.getY();
	            repaint();
	        }

	        @Override
	        public void mouseDragged(MouseEvent e) {
	            if (draggedCell == -1) return;

	            dragCenter.setLocation(e.getX() + offsetX, e.getY() + offsetY);
	            repaint();
	        }

	        @Override
	        public void mouseReleased(MouseEvent e) {
	            if (!SwingUtilities.isLeftMouseButton(e) || draggedCell == -1) return;

	            int targetCell = cellAt(e.getX(), e.getY());
	            unitManager.moveUnit(draggedCell, targetCell);
	            draggedCell = -1;
	            repaint();
	        }
	    };

	    addMouseListener(mouse);       // 누르기와 놓기
	    addMouseMotionListener(mouse); // 누른 채 움직이기
	}
	
	//전체적인 배경을 그리는 함수
	static void drawBoardBackground(Graphics g) {
		//몬스터 이동 경로
		g.setColor(new Color(139,90,43));
		g.fillRect(0, 40, 480, 480);
		
		// 아군 배치 영역
		int gridSize = GRID_COUNT * CELL_SIZE;
		g.setColor(new Color(144, 190, 110));
		g.fillRect(GRID_X, GRID_Y, gridSize, gridSize);

		// 내부에 세로선 3개와 가로선 3개를 그려 16칸으로 나눈다.
		g.setColor(new Color(95, 140, 78));
		for (int i = 1; i < GRID_COUNT; i++) {
		    int x = GRID_X + i * CELL_SIZE;
		    int y = GRID_Y + i * CELL_SIZE;

		    g.drawLine(x, GRID_Y, x, GRID_Y + gridSize - 1);
		    g.drawLine(GRID_X, y, GRID_X + gridSize - 1, y);
		}
	}
	
	//배경 그리기
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		
		drawBoardBackground(g);
		unitManager.drawUnits(g, GRID_X, GRID_Y, CELL_SIZE, draggedCell);
		//배경을 모두 그린 뒤 그 위에 몬스터를 그림
		monsterManager.drawMonsters(g);

		//상단 상태 표시줄
		g.setColor(new Color(45,45,45));
		g.fillRect(0,0,480,40);

		g.setColor(Color.WHITE);
		g.setFont(new Font("Arial", Font.BOLD, 18));
		g.drawString("Wave: " + wave, 10, 25);

		g.drawImage(timerImage, 410,4,32,32,this);
		g.drawString(": "+NextTime, 440, 25);
		
		if (draggedCell != -1) {
		    unitManager.drawUnit(g, draggedCell, dragCenter.x, dragCenter.y);
		}
	}

	//게임 타이머를 멈추고 몬스터 스폰을 멈추는 함수
	public void stopGame() {
	    waveTimer.stop();
	    moveTimer.stop();
	    monsterManager.stopSpawning();
	}
}
