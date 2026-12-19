
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.util.*;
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
    // 최종 순위를 이미 받았는지 확인
    private boolean rankResultReceived = false;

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

    // 현재 접속한 상대의 이름을 참가 순서대로 저장한다.
    private final Set<String> opponentNames = new LinkedHashSet<>();

    // 게임 화면에서 플레이어 패널을 찾을 때 사용한다.
    private final Map<String, PlayerPreview> previews = new LinkedHashMap<>();

    public WaitingRoom(
        String name,
        String ip,
        int port,
        boolean isHost,
        GameServer server,
        GameMain mainFrame
    ) throws IOException {

        // 닉네임에서 참가자 목록 구분 문자를 제거한다.
        this.userName = name.replace(",", "")
                            .replace(";", "")
                            .trim();

        this.isHost = isHost;
        this.server = server;
        this.mainFrame = mainFrame;

        setTitle("게임 대기실");
        setSize(700, 550);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        // 전체 화면 구성
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(new EmptyBorder(15, 15, 15, 15));

        // 상단 영역
        JPanel topPanel = new JPanel(new BorderLayout());

        JLabel title = new JLabel("GAME WAITING ROOM");
        title.setFont(new Font("맑은 고딕", Font.BOLD, 22));

        lblCount = new JLabel("참가 인원: 0 / 4");

        topPanel.add(title, BorderLayout.WEST);
        topPanel.add(lblCount, BorderLayout.EAST);

        // 참가자 목록 영역
        JPanel leftPanel = new JPanel(new BorderLayout(5, 5));

        JLabel playerTitle = new JLabel("참가자 목록");

        playerModel = new DefaultListModel<>();
        playerList = new JList<>(playerModel);

        JScrollPane playerScroll = new JScrollPane(playerList);
        playerScroll.setPreferredSize(new Dimension(190, 300));

        leftPanel.add(playerTitle, BorderLayout.NORTH);
        leftPanel.add(playerScroll, BorderLayout.CENTER);

        // 대기실 채팅 영역
        JPanel rightPanel = new JPanel(new BorderLayout(5, 5));

        JLabel chatTitle = new JLabel("대기실 채팅");

        chatArea = new JTextArea();
        chatArea.setEditable(false);

        JScrollPane chatScroll = new JScrollPane(chatArea);

        JPanel inputPanel = new JPanel(new BorderLayout(5, 5));

        txtChat = new JTextField();
        JButton btnSend = new JButton("전송");

        inputPanel.add(txtChat, BorderLayout.CENTER);
        inputPanel.add(btnSend, BorderLayout.EAST);

        rightPanel.add(chatTitle, BorderLayout.NORTH);
        rightPanel.add(chatScroll, BorderLayout.CENTER);
        rightPanel.add(inputPanel, BorderLayout.SOUTH);

        // 참가자 목록과 채팅 영역을 중앙에 배치한다.
        JPanel centerPanel = new JPanel(new BorderLayout(10, 10));

        centerPanel.add(leftPanel, BorderLayout.WEST);
        centerPanel.add(rightPanel, BorderLayout.CENTER);

        // 하단 버튼 영역
        JPanel bottomPanel = new JPanel(new BorderLayout(5, 5));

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

        // 방장은 준비 버튼을 사용하지 않는다.
        if (isHost) {
            btnReady.setVisible(false);
        }

        // 일반 참가자는 게임 시작 버튼을 사용하지 않는다.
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

        // 서버 접속
        client = new GameClient();

        client.connect(
            ip,
            port,
            userName,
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

                            JOptionPane.showMessageDialog(
                                mainFrame,
                                message
                            );

                            return;
                        }

                        lblStatus.setText(message);
                        btnReady.setEnabled(false);
                        btnStart.setEnabled(false);
                    });
                }
            }
        );

        // 창 닫기 이벤트
        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {
                returnToMain();
            }
        });
    }

    // 대기실 채팅 전송
    
private void sendChat() {

    String message = txtChat.getText().trim();

    if (message.isEmpty()) {
        return;
    }

    // 도움말
    if (message.equals("/help")) {

        appendChat("[SYSTEM] 명령어 목록");
        appendChat("/help : 명령어 확인");
        appendChat("/w 닉네임 메시지 : 귓속말");

        // 게임 시작 전 대기실에서만 강퇴 명령어 안내
        if (gameScreen == null) {
            appendChat("/kick 닉네임 : 참가자 강퇴 (방장 전용)");
        }
    }

    // 귓속말
    else if (message.startsWith("/w ") ||
             message.startsWith("/whisper ")) {

        String[] data = message.split("\\s+", 3);

        if (data.length < 3) {

            appendChat("[SYSTEM] 사용법: /w 닉네임 메시지");

        } else {

            client.sendWhisper(data[1], data[2]);
        }
    }

    // 강퇴
    else if (message.equals("/kick") ||
             message.startsWith("/kick ")) {

        // 게임이 시작된 이후에는 강퇴할 수 없다.
        if (gameScreen != null) {

            appendChat("[SYSTEM] 게임 중에는 강퇴할 수 없습니다.");

        } else if (!isHost) {

            appendChat("[SYSTEM] 방장만 사용할 수 있습니다.");

        } else {

            String[] data = message.split("\\s+", 2);

            if (data.length < 2 ||
                data[1].trim().isEmpty()) {

                appendChat("[SYSTEM] 사용법: /kick 닉네임");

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
    txtChat.requestFocusInWindow();
}


    // 서버에서 받은 메시지를 명령어에 따라 처리한다.
    private void receiveMessage(String message) {

        String[] data = message.split("\\s+", 2);

        String command = data[0];

        String content = data.length > 1 ? data[1] : "";

        switch (command) {

            // 방장으로 접속
            case "/welcome":

                if (content.equals("HOST")) {

                    lblStatus.setText("방장으로 접속했습니다.");
                    btnReady.setVisible(false);

                } else if (content.equals("PLAYER")) {

                    lblStatus.setText("참가자로 접속했습니다.");
                    btnReady.setVisible(true);
                    btnReady.setEnabled(true);
                }
                break;

            // 방 인원 초과
            case "/full":

                JOptionPane.showMessageDialog(
                    this,
                    "방 인원이 가득 찼거나 게임이 시작되었습니다."
                );

                returnToMain();
                break;

            // 입장 거부
            case "/reject":

                if (content.equals("DUPLICATE")) {

                    JOptionPane.showMessageDialog(
                        this,
                        "이미 사용 중인 닉네임입니다."
                    );

                } else if (content.equals("INVALID")) {

                    JOptionPane.showMessageDialog(
                        this,
                        "사용할 수 없는 닉네임입니다."
                    );
                }

                returnToMain();
                break;

            // 참가자 목록
            case "/players":

                updatePlayerList(content);
                break;

            // 일반 채팅
            case "/chat":

                String[] chatData = content.split("\\s+", 2);

                if (chatData.length == 2) {
                    appendChat(
                        "[" + chatData[0] + "] " + chatData[1]
                    );
                }
                break;

            // 귓속말 수신
            case "/whisper":

                String[] whisperData = content.split("\\s+", 2);

                if (whisperData.length == 2) {
                    appendChat(
                        "[귓속말] " + whisperData[0] +
                        " : " + whisperData[1]
                    );
                }
                break;

            // 귓속말 전송 확인
            case "/whisper_sent":

                String[] sentData = content.split("\\s+", 2);

                if (sentData.length == 2) {
                    appendChat(
                        "[귓속말 보냄] " + sentData[0] +
                        " : " + sentData[1]
                    );
                }
                break;

            // 강퇴
            case "/kicked":

                JOptionPane.showMessageDialog(
                    this,
                    content.isEmpty()
                        ? "방에서 강퇴되었습니다."
                        : content
                );

                returnToMain();
                break;

            // 방장이 나갔을 때
            case "/host_left":

                JOptionPane.showMessageDialog(
                    this,
                    "방장이 방을 나갔습니다."
                );

                returnToMain();
                break;

            // 카운트다운
            case "/countdown":

                lblCountdown.setText(
                    content + "초 후 게임 시작!"
                );
                break;

            // 카운트다운 취소
            case "/countdown_cancel":

                lblCountdown.setText(" ");
                appendChat("[SYSTEM] " + content);
                break;

            // 게임 시작
            case "/start":

                if (isReturning || gameScreen != null) {
                    return;
                }

                showGameScreen();
                break;

            // 다른 참가자의 게임 상태
            case "/waiting":
            case "/rest":
            case "/next_wave":
            case "/summon":
                if (gameScreen != null) {
                    gameScreen.receiveServerMessage(message);
                }
                break;
            // 플레이어 탈락 및 순위 갱신
            case "/rank_update":
                appendChat("[SYSTEM] 탈락 순위: " + content);
                break;
            // 탈락한 플레이어에게 결과 대기 안내
            case "/rank_waiting":
                // 최종 결과를 이미 받았다면 대기 화면으로 변경하지 않는다.
                if (!rankResultReceived) {
                    showRankWaitingScreen();
                }
                break;

            // 최종 순위 결과
            case "/rank_result":
                 // 최종 결과 수신 여부 저장
                rankResultReceived = true;

                // 모든 플레이어의 게임 동작 중지
                if(gameScreen != null){
                    gameScreen.stopGame();
                }

                // 최종 순위 화면 표시
                showRankResult(content);
                break;
            // 상대방 게임 상태 수신
            case "/state":
                //닉네임과 게임 상태 데이터 분리
                String[] parts = content.split(" ", 2);

                if(parts.length == 2){
                    // 해당 닉네임의 미리보기 화면 검색
                    PlayerPreview preview = previews.get(parts[0]);

                    if(preview != null){
                        preview.updateState(parts[1]);
                    }
                }
                // 게임 상태 처리는 게임 로직에서 연결한다.
                break;
        }
    }

    // [추가] 최종 순위를 기다리는 화면
    private void showRankWaitingScreen() {

        JPanel panel = new JPanel(new BorderLayout());

        JLabel label = new JLabel(
            "게임이 종료되었습니다. 최종 순위를 기다리는 중입니다.",
            SwingConstants.CENTER
        );

        label.setFont(new Font("맑은 고딕", Font.BOLD, 20));

        panel.add(label, BorderLayout.CENTER);

        setContentPane(panel);
        revalidate();
        repaint();
    }

    // [추가] 최종 순위 표시
    private void showRankResult(String content) {

        JPanel panel = new JPanel(new BorderLayout(10, 10));

        JLabel title = new JLabel(
            "최종 게임 순위",
            SwingConstants.CENTER
        );

        title.setFont(new Font("맑은 고딕", Font.BOLD, 24));

        JTextArea resultArea = new JTextArea();
        resultArea.setEditable(false);
        resultArea.setFont(new Font("맑은 고딕", Font.PLAIN, 18));

        String[] rankData = content.split(";");

        for (String rank : rankData) {

            if (!rank.trim().isEmpty()) {
                resultArea.append(rank + "\n");
            }
        }

        panel.add(title, BorderLayout.NORTH);
        panel.add(new JScrollPane(resultArea), BorderLayout.CENTER);

        JButton btnExit = new JButton("메인 화면");

        btnExit.addActionListener(e -> returnToMain());

        panel.add(btnExit, BorderLayout.SOUTH);

        setContentPane(panel);
        revalidate();
        repaint();
    }

    // 참가자 목록을 갱신한다.
    private void updatePlayerList(String data) {

        playerModel.clear();
        opponentNames.clear();

        String[] players = data.split(";");

        int count = 0;
        boolean allReady = true;
        boolean myReady = false;

        for (String player : players) {

            if (player.isEmpty()) {
                continue;
            }

            String[] info = player.split(",");

            if (info.length < 3) {
                continue;
            }

            String name = info[0];

            boolean host = Boolean.parseBoolean(info[1]);
            boolean ready = Boolean.parseBoolean(info[2]);

            String playerInfo = name;

            if (host) {

                playerInfo += " (방장)";

            } else {

                if (ready) {
                    playerInfo += " [준비 완료]";
                } else {
                    playerInfo += " [대기 중]";
                    allReady = false;
                }
            }

            // 내 준비 상태를 확인한다.
            if (name.equals(userName)) {

                myReady = ready;

            } else {

                // 다른 참가자의 이름을 저장한다.
                opponentNames.add(name);
            }

            playerModel.addElement(playerInfo);
            count++;
        }

        // 나간 참가자의 게임 화면 패널을 갱신한다.
        for (Map.Entry<String, PlayerPreview> entry :
             previews.entrySet()) {

            if (!opponentNames.contains(entry.getKey())) {
                entry.getValue().markLeft();
            }
        }

        lblCount.setText("참가 인원: " + count + " / 4");

        isReady = myReady;

        if (!isHost) {
            btnReady.setText(
                isReady ? "준비 취소" : "준비하기"
            );
        }

        // 방장은 최소 2명이고 모든 일반 참가자가 준비해야 시작할 수 있다.
        boolean canStart = count >= 2 && allReady;

        btnStart.setEnabled(isHost && canStart);
    }

    // 메인 화면으로 돌아간다.
    private void returnToMain() {

        if (isReturning) {
            return;
        }

        isReturning = true;

        if (gameScreen != null) {
            gameScreen.stopGame();
        }

        if (client != null) {
            client.close();
        }

        if (isHost && server != null && gameScreen == null) {
            server.stopServer();
        }

        dispose();
        mainFrame.setVisible(true);
    }

    // 게임 화면에서 사용할 채팅 패널을 생성한다.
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

        btnSend.addActionListener(e -> sendChat());
        txtChat.addActionListener(e -> sendChat());

        panel.add(scrollPane, BorderLayout.CENTER);
        panel.add(inputPanel, BorderLayout.SOUTH);

        return panel;
    }

    // 채팅창에 메시지를 표시한다.
    private void appendChat(String message) {

        if (chatArea == null) {
            return;
        }

        chatArea.append(message + "\n");

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // 게임 화면으로 전환한다.
    private void showGameScreen() {

        JPanel matchPanel = new JPanel(
            new BorderLayout(12, 0)
        );

        // 왼쪽에 게임 채팅창을 배치한다.
        JPanel gameChatPanel = createChatPanel();

        gameChatPanel.setPreferredSize(
            new Dimension(260, GameScreen.BOARD_HEIGHT)
        );

        matchPanel.add(
            gameChatPanel,
            BorderLayout.WEST
        );

        // 중앙에 게임 보드를 배치한다.
        gameScreen = new GameScreen(client);

        matchPanel.add(
            gameScreen,
            BorderLayout.CENTER
        );

        // 오른쪽에 다른 참가자의 화면을 배치한다.
        JPanel previewColumn = new JPanel(
            new GridLayout(0, 1, 0, 8)
        );

        previewColumn.setPreferredSize(
            new Dimension(220, GameScreen.BOARD_HEIGHT)
        );

        for (String name : opponentNames) {

            PlayerPreview preview = new PlayerPreview(name);

            previews.put(name, preview);

            previewColumn.add(preview);
        }

        matchPanel.add(
            previewColumn,
            BorderLayout.EAST
        );

        setTitle("Defend My Land - " + userName);

        setContentPane(matchPanel);

        // 변경된 화면 크기에 맞춰 창 크기를 조절한다.
        pack();

        setLocationRelativeTo(null);
    }
}
