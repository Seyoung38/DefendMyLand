
import java.awt.*;
import java.io.IOException;
import javax.swing.*;

public class GameMain extends JFrame {

    public GameMain() {

        setTitle("Multi Game");
        setSize(500, 400);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel panel = new JPanel(null);
        panel.setBackground(Color.WHITE);

        JLabel title = new JLabel("MULTI GAME");
        title.setFont(new Font("맑은 고딕", Font.BOLD, 32));
        title.setHorizontalAlignment(SwingConstants.CENTER);
        title.setBounds(100, 70, 300, 60);
        panel.add(title);

        JButton btnCreate = new JButton("방 만들기");
        btnCreate.setBounds(125, 180, 250, 45);
        panel.add(btnCreate);

        JButton btnFind = new JButton("방 찾기");
        btnFind.setBounds(125, 240, 250, 45);
        panel.add(btnFind);

        // 방 만들기
        btnCreate.addActionListener(e -> {

            String name = JOptionPane.showInputDialog(
                this, "닉네임을 입력하세요.");

            if (name == null || name.trim().isEmpty()) {
                return;
            }

            String port = JOptionPane.showInputDialog(
                this, "포트 번호를 입력하세요.", "30000");

            if (port == null) {
                return;
            }

            GameServer server = null;

            try {

                int portNumber = Integer.parseInt(port);

                if (portNumber < 1024 || portNumber > 65535) {
                    JOptionPane.showMessageDialog(
                        this, "포트 번호는 1024~65535 사이로 입력하세요.");
                    return;
                }

                server = new GameServer(portNumber);
                server.start(); // 서버 실행

                WaitingRoom room = new WaitingRoom(
                    name.trim(), "127.0.0.1",
                    portNumber, true, server, this); // 대기방 하나 만들기

                room.setVisible(true); // 대기화면 표시
                setVisible(false); // 메인화면 숨기기

            } catch (NumberFormatException ex) {

                JOptionPane.showMessageDialog(
                    this, "포트 번호를 숫자로 입력하세요.");

            } catch (IOException ex) {

                if (server != null) {
                    server.stopServer();
                }

                JOptionPane.showMessageDialog(
                    this, "방 생성 실패: " + ex.getMessage());
            }
        });

        // 방 찾기
        btnFind.addActionListener(e -> {

            JTextField nameField = new JTextField();
            JTextField ipField = new JTextField("127.0.0.1");
            JTextField portField = new JTextField("30000");

            Object[] message = {
                "닉네임", nameField,
                "IP 주소", ipField,
                "포트 번호", portField
            };

            int result = JOptionPane.showConfirmDialog(
                this, message, "방 접속",
                JOptionPane.OK_CANCEL_OPTION);

            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            String name = nameField.getText().trim();
            String ip = ipField.getText().trim();
            String port = portField.getText().trim();

            if (name.isEmpty() || ip.isEmpty() || port.isEmpty()) {

                JOptionPane.showMessageDialog(
                    this, "모든 정보를 입력하세요.");
                return;
            }

            try {

                int portNumber = Integer.parseInt(port);

                if (portNumber < 1024 || portNumber > 65535) {
                    JOptionPane.showMessageDialog(
                        this, "포트 번호를 확인하세요.");
                    return;
                }

                WaitingRoom room = new WaitingRoom(
                    name, ip, portNumber, false, null, this);

                room.setVisible(true);
                setVisible(false);

            } catch (NumberFormatException ex) {

                JOptionPane.showMessageDialog(
                    this, "포트 번호를 숫자로 입력하세요.");

            } catch (IOException ex) {

                JOptionPane.showMessageDialog(
                    this, "서버 접속 실패: " + ex.getMessage());
            }
        });

        add(panel);
        setVisible(true);
    }

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> new GameMain());
    }
}
