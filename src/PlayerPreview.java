import java.awt.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;

public class PlayerPreview extends JPanel {
	private final String playerName;
	private final TitledBorder titleBorder;
	
	PlayerPreview(String playerName){
		this.playerName = playerName;
		titleBorder = BorderFactory.createTitledBorder(playerName + " - 상태 대기중");
	}
	
	void markLeft() {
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
		}finally {
			board.dispose();
		}
	}
}
