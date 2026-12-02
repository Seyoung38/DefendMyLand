import javax.swing.*;

public class Main{
    public static void main(String[] args){
        SwingUtilities.invokeLater(() -> {
			JFrame frame = new JFrame("Defend My Land!");
			frame.setDefaultCloseOperation(
					JFrame.EXIT_ON_CLOSE
			);
			
			frame.add(new GameScreen());
			frame.pack();
			frame.setLocationRelativeTo(null);
			frame.setVisible(true);
		});
    }
}