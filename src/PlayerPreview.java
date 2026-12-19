import java.awt.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;

public class PlayerPreview extends JPanel {
	private final String playerName;
	private final TitledBorder titleBorder;

	// 상대방 유닛 정보
	private UnitManager units = 
		new UnitManager(GameScreen.GRID_COUNT);

	// 상대방 몬스터 정보
	private java.util.List<MonsterManager.Monster> mobs = 
		java.util.List.of();

	// 상대방 퇴장 여부
	private boolean left;
	
	PlayerPreview(String playerName){
		this.playerName = playerName;
		titleBorder = BorderFactory.createTitledBorder(
			playerName + " - 상태 대기중"
		);

		setBorder(titleBorder);
	}
	
	void markLeft() {
		left = true;
		titleBorder.setTitle(playerName + " - 퇴장");
		repaint();
	}
	
	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		
		//닉네임과 테두리를 제외한 실제 그리기 공간
		Insets insets = getInsets();
		int width = getWidth() - insets.left - insets.right;
		int height = getHeight() - insets.top - insets.bottom;
		if(width <= 0 || height <= 0) {
			return;
		}
		
		double scale = Math.min((double)width / GameScreen.BOARD_WIDTH,
								(double)height / GameScreen.BOARD_HEIGHT);
		
		double x = insets.left + (width - GameScreen.BOARD_WIDTH*scale)/2;
		double y = insets.top + (height - GameScreen.BOARD_HEIGHT*scale)/2;
		
		Graphics2D board = (Graphics2D) g.create();
		try {
			board.translate(x, y);
			board.scale(scale, scale);
			GameScreen.drawBoardBackground(board);

			// 퇴장하지 않은 상대방의 실제 게임 화면 출력
			if(!left){
				units.drawUnits(
					board,
					GameScreen.GRID_X,
					GameScreen.GRID_Y,
					GameScreen.CELL_SIZE,
					-1
				);

				// 상대방 몬스터와 체력바 그리기
				for(MonsterManager.Monster monster : mobs){
					monster.draw(board);
				}
			}
		}finally {
			board.dispose();
		}
	}

	// 서버에서 전달받은 상대방 게임 정보 갱신
	void updateState(String state){
		if(left || state.length() > 8192) return;

		try {
			String[] rows = state.split(";", -1);
			String[] h = rows[0].split(",");

			//기본 정보 검사
			if(h.length != 5 ||
				!h[4].matches("PLAY|REST|WAIT|OUT")){
				return;
			}

			String title = playerName
				+ " W" + Integer.parseInt(h[0])
				+ " " + Integer.parseInt(h[1])
				+ " HP" + Integer.parseInt(h[2])
				+ " G" + Integer.parseInt(h[3])
				+ " " + h[4];

			// 새로운 상태를 임시로 저장
			UnitManager next = new UnitManager(GameScreen.GRID_COUNT);

			var list = new java.util.ArrayList<MonsterManager.Monster>();

			for(int i = 1; i < rows.length; i++){
				String[] data = rows[i].split(",",-1);

				// 유닛 정보 복원
				if(data.length == 7 && data[0].equals("U")){
					next.readUnit(data);
				}

				//몬스터 정보 복원
				else if(data.length == 8 && data[0].equals("M")){
					list.add(MonsterManager.readMonster(data));
				}else{
					return;
				}
			}

			// 모든 데이터가 정상인 경우 화면에 반영
			units = next;
			mobs = list;

			titleBorder.setTitle(title);
			repaint();
		} catch (IllegalArgumentException |
             IndexOutOfBoundsException e) {
				return;
		}
	}
}
