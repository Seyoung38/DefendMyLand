import java.util.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class WaitingRoom extends JFrame {

    private GameClient client;
    private GameServer server;
    private GameMain mainFrame;

    private String userName;

    private boolean isHost;
    private boolean isReady = false;
    private boolean isReturning = false;

    private JLabel lblCount;
    private JLabel lblStatus;
    private JLabel lblCountdown;

    private DefaultListModel<String> playerModel;
    private JList<String> playerList;

    private JTextArea chatArea;
    private JTextField txtChat;

    private JButton btnReady;
    private JButton btnStart;
    
    private GameScreen gameScreen;
    
    //현재 접속한 상대의 이름을 참가 순서대로 보관
    private final Set<String> opponentNames = new LinkedHashSet<>();
    //게임 시작 때 만들어진 패널을 닉네임으로 찾을 때 사용
    private final Map<String, PlayerPreview> previews = new LinkedHashMap<>();
    

    public WaitingRoom(
        String name,
        String ip,
        int port,
        boolean isHost,
        GameServer server,
        GameMain mainFrame
    ) throws IOException {
    	//현재 서버는 닉네임에서 이 세 문자를 제거한 뒤 참가자 목록에 넣습니다
    	this.userName = name.replace(",", "")
                .replace(";", "")
                .replace("|", "")
                .trim();
        this.isHost = isHost;
        this.server = server;
        this.mainFrame = mainFrame;

        setTitle("게임 대기실");
        setSize(700, 550);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        // 전체 화면
        JPanel mainPanel = new JPanel(
            new BorderLayout(10, 10)
        );

        mainPanel.setBorder(
            new EmptyBorder(15, 15, 15, 15)
        );

        // ------------------------------
        // 상단 영역
        // ------------------------------

        JPanel topPanel = new JPanel(
            new BorderLayout()
        );

        JLabel title = new JLabel("GAME WAITING ROOM");

        title.setFont(
            new Font("맑은 고딕", Font.BOLD, 22)
        );

        lblCount = new JLabel("참가 인원: 0 / 4");

        topPanel.add(title, BorderLayout.WEST);
        topPanel.add(lblCount, BorderLayout.EAST);

        // ------------------------------
        // 참가자 목록
        // ------------------------------

        JPanel leftPanel = new JPanel(
            new BorderLayout(5, 5)
        );

        JLabel playerTitle = new JLabel("참가자 목록");

        playerModel = new DefaultListModel<>();

        playerList = new JList<>(playerModel);

        JScrollPane playerScroll =
            new JScrollPane(playerList);

        playerScroll.setPreferredSize(
            new Dimension(190, 300)
        );

        leftPanel.add(playerTitle, BorderLayout.NORTH);
        leftPanel.add(playerScroll, BorderLayout.CENTER);

        // ------------------------------
        // 채팅 영역
        // ------------------------------

        JPanel rightPanel = new JPanel(
            new BorderLayout(5, 5)
        );

        JLabel chatTitle = new JLabel("대기실 채팅");

        chatArea = new JTextArea();
        chatArea.setEditable(false);

        JScrollPane chatScroll =
            new JScrollPane(chatArea);

        JPanel inputPanel = new JPanel(
            new BorderLayout(5, 5)
        );

        txtChat = new JTextField();

        JButton btnSend = new JButton("전송");

        inputPanel.add(txtChat, BorderLayout.CENTER);
        inputPanel.add(btnSend, BorderLayout.EAST);

        rightPanel.add(chatTitle, BorderLayout.NORTH);
        rightPanel.add(chatScroll, BorderLayout.CENTER);
        rightPanel.add(inputPanel, BorderLayout.SOUTH);

        // ------------------------------
        // 중앙 영역
        // ------------------------------

        JPanel centerPanel = new JPanel(
            new BorderLayout(10, 10)
        );

        centerPanel.add(leftPanel, BorderLayout.WEST);
        centerPanel.add(rightPanel, BorderLayout.CENTER);

        // ------------------------------
        // 하단 버튼 영역
        // ------------------------------

        JPanel bottomPanel = new JPanel(
            new BorderLayout(5, 5)
        );

        JPanel buttonPanel = new JPanel(
            new FlowLayout(FlowLayout.CENTER)
        );

        btnReady = new JButton("준비하기");
        btnStart = new JButton("게임 시작");

        JButton btnExit = new JButton("메인 화면");

        lblStatus = new JLabel("서버 연결 중...");
        lblCountdown = new JLabel(" ");

        lblCountdown.setFont(
            new Font("맑은 고딕", Font.BOLD, 20)
        );

        btnReady.setEnabled(false);
        btnStart.setEnabled(false);

        // 방장은 준비 버튼을 사용하지 않음
        if (isHost) {
            btnReady.setVisible(false);
        }

        // 일반 참가자는 시작 버튼을 사용하지 않음
        if (!isHost) {
            btnStart.setVisible(false);
        }

        buttonPanel.add(btnReady);
        buttonPanel.add(btnStart);
        buttonPanel.add(btnExit);

        bottomPanel.add(lblStatus, BorderLayout.NORTH);
        bottomPanel.add(lblCountdown, BorderLayout.CENTER);
        bottomPanel.add(buttonPanel, BorderLayout.SOUTH);

        mainPanel.add(topPanel, BorderLayout.NORTH);
        mainPanel.add(centerPanel, BorderLayout.CENTER);
        mainPanel.add(bottomPanel, BorderLayout.SOUTH);

        add(mainPanel);

        // ------------------------------
        // 버튼 이벤트
        // ------------------------------

        // 채팅 전송 버튼
        btnSend.addActionListener(e -> sendChat());

        // Enter 키로 채팅 전송
        txtChat.addActionListener(e -> sendChat());

        // 준비 버튼
        btnReady.addActionListener(e -> {

            isReady = !isReady;

            client.setReady(isReady);

            btnReady.setText(
                isReady ? "준비 취소" : "준비하기"
            );
        });

        // 게임 시작 버튼
        btnStart.addActionListener(e -> {

            if (isHost) {
                client.startGame();
            }
        });

        // 메인 화면 버튼
        btnExit.addActionListener(e -> returnToMain());

        // ------------------------------
        // 서버 접속
        // ------------------------------

        client = new GameClient();

        client.connect(
            ip,
            port,
            name,
            new GameClient.GameListener() {

                @Override
                public void onMessage(String message) {

                    SwingUtilities.invokeLater(() -> {
                        receiveMessage(message);
                    });
                }

                @Override
                public void onDisconnected(String message) {
                    SwingUtilities.invokeLater(() -> {
                        if (isReturning) {
                            return;
                        }

                        if (gameScreen != null) {
                            returnToMain();
                            JOptionPane.showMessageDialog(mainFrame, message);
                            return;
                        }

                        lblStatus.setText(message);
                        btnReady.setEnabled(false);
                        btnStart.setEnabled(false);
                    });
                }
            }
        );

        // ------------------------------
        // 창 닫기 이벤트
        // ------------------------------

        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {
                returnToMain();
            }
        });
    }

    // ==================================================
    // 채팅 전송
    // ==================================================

    private void sendChat() {

        String message = txtChat.getText().trim();

        if (message.isEmpty()) {
            return;
        }

        // 도움말 명령어
        if (message.equals("/help")) {

            chatArea.append(
                "[SYSTEM] 명령어 목록\n"
                + "/help : 명령어 확인\n"
                + "/w 닉네임 메시지 : 귓속말\n"
                + "/kick 닉네임 : 참가자 강퇴 (방장 전용)\n"
            );
        }

        // 귓속말 명령어
        else if (message.startsWith("/w ")) {

            String[] data = message.split(" ", 3);

            if (data.length < 3) {

                chatArea.append(
                    "[SYSTEM] 사용법: /w 닉네임 메시지\n"
                );

            } else {

                client.sendWhisper(data[1], data[2]);
            }
        }

        // 강퇴 명령어
        else if (message.startsWith("/kick ")) {

            if (!isHost) {

                chatArea.append(
                    "[SYSTEM] 방장만 사용할 수 있습니다.\n"
                );

            } else {

                String[] data = message.split(" ", 2);

                if (data.length < 2 ||
                    data[1].trim().isEmpty()) {

                    chatArea.append(
                        "[SYSTEM] 사용법: /kick 닉네임\n"
                    );

                } else {

                    client.kickPlayer(data[1].trim());
                }
            }
        }

        // 일반 채팅
        else {

            client.sendChat(message);
        }

        txtChat.setText("");

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // ==================================================
    // 서버 메시지 수신
    // ==================================================

    private void receiveMessage(String message) {

        // 방장 접속
        if (message.equals("WELCOME|HOST")) {

            lblStatus.setText("방장으로 접속했습니다.");

            // 방장은 준비 버튼을 사용하지 않음
            btnReady.setVisible(false);
        }

        // 참가자 접속
        else if (message.equals("WELCOME|PLAYER")) {

            lblStatus.setText("참가자로 접속했습니다.");

            btnReady.setVisible(true);
            btnReady.setEnabled(true);
        }

        // 방 인원 초과
        else if (message.equals("FULL")) {

            JOptionPane.showMessageDialog(
                this,
                "방 인원이 가득 찼거나 게임이 시작되었습니다."
            );

            returnToMain();
        }

        // 중복 닉네임
        else if (message.equals("REJECT|DUPLICATE")) {

            JOptionPane.showMessageDialog(
                this,
                "이미 사용 중인 닉네임입니다."
            );

            returnToMain();
        }

        // 잘못된 닉네임
        else if (message.equals("REJECT|INVALID")) {

            JOptionPane.showMessageDialog(
                this,
                "사용할 수 없는 닉네임입니다."
            );

            returnToMain();
        }

        // 참가자 목록
     // 참가자 목록
        else if (message.startsWith("STATE|")) {
            updatePlayerList(message.substring(6));
        }

        // 일반 채팅
        else if (message.startsWith("CHAT|")) {

            String[] data = message.split("\\|", 3);

            if (data.length == 3) {

                chatArea.append(
                    "[" + data[1] + "] " + data[2] + "\n"
                );

                chatArea.setCaretPosition(
                    chatArea.getDocument().getLength()
                );
            }
        }

        // 귓속말
        else if (message.startsWith("WHISPER|")) {

            String[] data = message.split("\\|", 3);

            if (data.length == 3) {

                chatArea.append(
                    "[귓속말] " + data[1] + " : "
                    + data[2] + "\n"
                );
            }
        }
        
        // 내가 보낸 귓속말을 서버가 확인해 준 경우
        else if (message.startsWith("WHISPER_SENT|")) {
            String[] data = message.split("\\|", 3);

            if (data.length == 3) {
                appendChat("[귓속말 보냄] " + data[1] + " : " + data[2]);
            }
        }

        // 강퇴당했을 때
        else if (message.startsWith("KICKED")) {

            JOptionPane.showMessageDialog(
                this,
                "방에서 강퇴되었습니다."
            );

            returnToMain();
        }

        // 방장이 나갔을 때
        else if (message.equals("HOST_LEFT")) {

            JOptionPane.showMessageDialog(
                this,
                "방장이 방을 나갔습니다."
            );

            returnToMain();
        }

        // 카운트다운
        else if (message.startsWith("COUNTDOWN|")) {

            String[] data = message.split("\\|");

            if (data.length == 2) {

                lblCountdown.setText(
                    data[1] + "초 후 게임 시작!"
                );
            }
        }

        // 게임 시작
        else if (message.equals("START")) {
            if (isReturning || gameScreen != null) {
                return;
            }

            showGameScreen();
        }
    }

    // ==================================================
    // 참가자 목록 갱신
    // ==================================================

    private void updatePlayerList(String data) {

        playerModel.clear();
        
        opponentNames.clear();

        String[] players = data.split(";");

        // 현재 방의 전체 인원
        int count = 0;

        // 일반 참가자들의 준비 상태
        boolean allReady = true;

        // 내 준비 상태
        boolean myReady = false;

        for (int i = 0; i < players.length; i++) {

            if (players[i].isEmpty()) {
                continue;
            }

            String[] info = players[i].split(",");

            if (info.length < 3) {
                continue;
            }

            String name = info[0];

            boolean host =
                Boolean.parseBoolean(info[1]);

            boolean ready =
                Boolean.parseBoolean(info[2]);

            String playerInfo = name;

            // 방장 표시
            if (host) {

                playerInfo += " (방장)";

                // 방장은 준비 상태를 검사하지 않음
            }

            // 일반 참가자
            else {

                if (ready) {

                    playerInfo += " [준비 완료]";

                } else {

                    playerInfo += " [대기 중]";

                    // 일반 참가자가 준비하지 않았다면
                    // 전체 준비 완료 상태가 아님
                    allReady = false;
                }
            }

            // 현재 접속한 사용자의 준비 상태 확인
            if (name.equals(userName)) {
                myReady = ready;
            } else {
            	//플레이어 이름 저장
                opponentNames.add(name);
            }
            playerModel.addElement(playerInfo);

            // 방장도 전체 인원수에는 포함
            count++;
        }
        
        for(Map.Entry<String, PlayerPreview> entry : previews.entrySet()) {
        	if(!opponentNames.contains(entry.getKey())) {
        		entry.getValue().markLeft();
        	}
        }

        // 인원 표시
        lblCount.setText(
            "참가 인원: " + count + " / 4"
        );

        // 내 준비 상태 갱신
        isReady = myReady;

        if (!isHost) {

            btnReady.setText(
                isReady ? "준비 취소" : "준비하기"
            );
        }

        // ==========================================
        // 게임 시작 조건
        // ==========================================

        // 최소 2명: 방장 1명 + 참가자 1명
        // 준비 완료 조건: 일반 참가자만 검사
        boolean canStart = count >= 2 && allReady;

        // 방장에게만 시작 버튼 표시 및 활성화
        btnStart.setEnabled(
            isHost && canStart
        );
    }

    // ==================================================
    // 메인 화면으로 돌아가기
    // ==================================================

    private void returnToMain() {

        // 중복 실행 방지
        if (isReturning) {
            return;
        }

        isReturning = true;
        
        if (gameScreen != null) {
            gameScreen.stopGame();
        }

        // 서버 연결 종료
        if (client != null) {
            client.close();
        }

        // 방장이 나가면 서버 종료
        if (isHost && server != null) {
            server.stopServer();
        }

        // 대기실 닫기
        dispose();

        // 메인 화면 표시
        mainFrame.setVisible(true);
    }
    
    // [추가] 게임 중 사용할 채팅 패널을 새로 만든다.
    // 대기실 채팅창을 재사용하지 않으므로 대기실 채팅 내역은 넘어오지 않는다.
    private JPanel createChatPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setBorder(
            BorderFactory.createTitledBorder("게임 채팅")
        );

        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);

        JScrollPane scrollPane = new JScrollPane(chatArea);

        txtChat = new JTextField();
        JButton btnSend = new JButton("전송");

        JPanel inputPanel = new JPanel(new BorderLayout(5, 5));
        inputPanel.add(txtChat, BorderLayout.CENTER);
        inputPanel.add(btnSend, BorderLayout.EAST);

        // 전송 버튼과 Enter 키 모두 같은 전송 함수를 사용한다.
        btnSend.addActionListener(e -> sendGameChat());
        txtChat.addActionListener(e -> sendGameChat());

        panel.add(scrollPane, BorderLayout.CENTER);
        panel.add(inputPanel, BorderLayout.SOUTH);

        return panel;
    }
    // 채팅 입력창의 명령어를 확인하고 서버로 전송한다.
    // 채팅 입력창의 명령어를 확인하고 서버로 전송한다.
       private void sendGameChat() {

           // 서버에 연결되어 있는지 확인
           if (client == null) {
               appendChat("[SYSTEM] 네트워크에 연결되어 있지 않습니다.");
               txtChat.setText("");
               return;
           }

           String message = txtChat.getText().trim();

           // 입력 내용이 없으면 종료
           if (message.isEmpty()) {
               return;
           }

           // 입력한 메시지를 공백 기준으로 분리
           String[] data = message.split("\\s+", 2);

           // 첫 번째 문자열을 명령어로 저장
           String command = data[0];

           // 명령어 뒤에 있는 나머지 내용을 저장
           String content = data.length > 1 ? data[1] : "";

           // 명령어에 따라 처리
           switch (command) {

               // 도움말
               case "/help":
                   appendChat("[SYSTEM] 명령어 목록");
                   appendChat("/help : 명령어 확인");
                   appendChat("/w 닉네임 메시지 : 귓속말");
                   break;

               // 귓속말
               case "/w":

                   // 닉네임과 메시지가 모두 입력되었는지 확인
                   String[] whisperData = content.split("\\s+", 2);

                   if (whisperData.length < 2 ||
                       whisperData[1].trim().isEmpty()) {

                       appendChat("[SYSTEM] 사용법: /w 닉네임 메시지");

                   } else {
                       // 서버로 귓속말 전송
                       client.sendWhisper(
                           whisperData[0],
                           whisperData[1]
                       );
                   }
                   break;

               // 등록되지 않은 명령어
               default:

                   // /로 시작하는 입력은 명령어로 판단
                   if (command.startsWith("/")) {
                       appendChat("[SYSTEM] 알 수 없는 명령어입니다. /help를 입력하세요.");
                   }

                   // 일반 채팅
                   else {
                       client.sendChat(message);
                   }
                   break;
           }

           // 입력창 초기화
           txtChat.setText("");

           // 입력창에 다시 포커스
           txtChat.requestFocusInWindow();
       }
    
       // 채팅창에 메시지를 표시하고 스크롤을 가장 아래로 이동한다.
       private void appendChat(String message) {
           if (chatArea == null) {
               return;
           }

           chatArea.append(message + "\n");
           chatArea.setCaretPosition(chatArea.getDocument().getLength());
       }
    
    private void showGameScreen() {
        JPanel matchPanel = new JPanel(new BorderLayout(12, 0));
        
        //채팅 화면 추가 
        JPanel gameChatPanel = createChatPanel();
        gameChatPanel.setPreferredSize(new Dimension(260, GameScreen.BOARD_HEIGHT));
        matchPanel.add(gameChatPanel, BorderLayout.WEST);

        gameScreen = new GameScreen();
        matchPanel.add(gameScreen, BorderLayout.CENTER);
        //이 부분까지
        
        JPanel previewColumn = new JPanel(new GridLayout(0, 1, 0, 8));
        previewColumn.setPreferredSize(new Dimension(220, GameScreen.BOARD_HEIGHT));

        for (String name : opponentNames) {
            PlayerPreview preview = new PlayerPreview(name);
            previews.put(name, preview);
            previewColumn.add(preview);
        }

        matchPanel.add(previewColumn, BorderLayout.EAST);

        setTitle("Defend My Land - " + userName);
        setContentPane(matchPanel);
        pack();
        setLocationRelativeTo(null);
    }
}
