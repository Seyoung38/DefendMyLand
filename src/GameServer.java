
import java.io.*;
import java.net.*;
import java.util.Collections;
import java.util.Comparator;
import java.util.Random;
import java.util.Vector;

public class GameServer {

    private ServerSocket serverSocket;
    private final Vector<ClientHandler> clients = new Vector<>();

    private int port;
    private volatile boolean running = true;
    private boolean gameStarted = false;
    private boolean gameHasStarted = false; // [추가] 게임이 한 번이라도 시작되었는지 확인
    private boolean countdownRunning = false;
    private int countdownNumber = 0;

    private static final int REST_TIME = 10; // 휴식 시간 설정
    private final Random random = new Random(); // 공격 대상 무작위 선택
    private volatile String currentPhase = "WAITING"; // 현재 게임 진행 단계
    private final Vector<RankEntry> rankings = new Vector<>();// 최종 순위 기록

    // 전체 참가자 수와 현재 생존자 수
    private int totalPlayers = 0;
    private int alivePlayers = 0;

    // 순위 기록용 클래스
    class RankEntry {
        String name;
        int rank;

        RankEntry(String name, int rank) {
            this.name = name;
            this.rank = rank;
        }
    }

    public GameServer(int port) {
        this.port = port;
    }

    // 서버를 실행하고 참가자의 접속을 기다린다.
    public void start() throws IOException {
        serverSocket = new ServerSocket(port);

        Thread serverThread = new Thread(() -> {
            System.out.println("게임 서버 실행");
            System.out.println("포트 번호 : " + port);

            while (running) {
                try {
                    Socket socket = serverSocket.accept();

                    DataInputStream in =
                        new DataInputStream(socket.getInputStream());

                    DataOutputStream out =
                        new DataOutputStream(socket.getOutputStream());

                    String name = in.readUTF().trim();

                    name = name.replace(",", "")
                               .replace(";", "")
                               .trim();

                    if (!isValidName(name)) {
                        out.writeUTF("/reject INVALID");
                        out.flush();
                        socket.close();
                        continue;
                    }

                    boolean rejected = false;
                    String rejectMessage = "";

                    synchronized (clients) {

                        if (clients.size() >= 4 ||
                        countdownRunning || gameStarted || gameHasStarted) {

                            rejected = true;
                            rejectMessage = "/full";

                        } else if (isDuplicateName(name)) {

                            rejected = true;
                            rejectMessage = "/reject DUPLICATE";

                        } else {

                            boolean isHost = clients.isEmpty();

                            ClientHandler client =
                                new ClientHandler(
                                    socket, in, out, name, isHost
                                );

                            clients.add(client);
                            client.start();

                            if (isHost) {
                                client.sendMessage("/welcome HOST");
                            } else {
                                client.sendMessage("/welcome PLAYER");
                            }
                        }
                    }

                    if (rejected) {
                        out.writeUTF(rejectMessage);
                        out.flush();
                        socket.close();
                        continue;
                    }

                    sendPlayerList();
                    broadcast("/chat SYSTEM " + name + "님이 입장했습니다.");

                } catch (IOException e) {
                    if (running) {
                        System.out.println("서버 오류: " + e.getMessage());
                    }
                }
            }
        });

        serverThread.start();
    }

    // 닉네임 형식을 검사한다.
    private boolean isValidName(String name) {
        return name != null &&
               name.matches("[가-힣a-zA-Z0-9_-]{1,12}");
    }

    // 중복 닉네임을 검사한다.
    private boolean isDuplicateName(String name) {
        for (ClientHandler client : clients) {
            if (client.name.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    // 모든 참가자에게 메시지를 보낸다.
    private void broadcast(String message) {
        synchronized (clients) {
            for (ClientHandler client : clients) {
                client.sendMessage(message);
            }
        }
    }

    // 메시지를 보낸 참가자를 제외하고 전송한다.
    private void broadcastExcept(ClientHandler sender, String message) {
        synchronized (clients) {
            for (ClientHandler client : clients) {
                if (client != sender) {
                    client.sendMessage(message);
                }
            }
        }
    }

    // 현재 참가자 목록을 전송한다.
    private void sendPlayerList() {

        StringBuilder message = new StringBuilder("/players ");

        synchronized (clients) {

            for (int i = 0; i < clients.size(); i++) {

                ClientHandler client = clients.get(i);

                message.append(client.name).append(",")
                       .append(client.isHost).append(",")
                       .append(client.isReady);

                if (i < clients.size() - 1) {
                    message.append(";");
                }
            }

            broadcast(message.toString());
        }
    }

    // 게임 시작 조건을 검사한다.
    private boolean canStart() {

        synchronized (clients) {

            if (clients.size() < 2) {
                return false;
            }

            for (ClientHandler client : clients) {

                if (!client.isHost && !client.isReady) {
                    return false;
                }
            }
        }

        return true;
    }

    // 방장의 게임 시작 요청을 처리한다.
    private void startCountdown(ClientHandler requester) {

        synchronized (clients) {

            if (!requester.isHost ||
                countdownRunning ||
                gameStarted ||
                gameHasStarted ||
                !canStart()) {

                requester.sendMessage(
                    "/chat SYSTEM 게임 시작 조건을 확인하세요. (최소 2명, 전원 준비)"
                );

                return;
            }

            countdownRunning = true;
            countdownNumber++;

            final int thisCountdown = countdownNumber;

            Thread countdownThread = new Thread(() -> {

                for (int count = 5; count >= 1; count--) {

                    synchronized (clients) {

                        if (!countdownRunning ||
                            thisCountdown != countdownNumber) {
                            return;
                        }

                        if (!canStart()) {

                            countdownRunning = false;

                            broadcast(
                                "/countdown_cancel 참가자 상태가 변경되어 시작이 취소되었습니다."
                            );

                            return;
                        }

                        broadcast("/countdown " + count);
                    }

                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                synchronized (clients) {

                    if (countdownRunning &&
                        thisCountdown == countdownNumber &&
                        canStart()) {

                        countdownRunning = false;
                        gameStarted = true;
                        
                        // 최초 게임 인원 및 생존자 수 저장
                        gameHasStarted = true;
                        totalPlayers = clients.size();
                        alivePlayers = totalPlayers;
                        rankings.clear();

                        for (ClientHandler client : clients) {
                            client.gameOver = false;
                            client.waveCleared = false;
                            client.rank = 0;
                        }

                        currentPhase = "BATTLE";
                        broadcast("/start");

                    } else if (countdownRunning &&
                               thisCountdown == countdownNumber) {

                        countdownRunning = false;

                        broadcast(
                            "/countdown_cancel 게임 시작 조건이 충족되지 않았습니다."
                        );
                    }
                }
            });

            countdownThread.start();
        }
    }

    // 귓속말을 전달한다.
    private void whisper(
        ClientHandler sender,
        String targetName,
        String text
    ) {

        synchronized (clients) {

            ClientHandler target = findClient(targetName);

            if (target == null) {
                sender.sendMessage(
                    "/chat SYSTEM 해당 참가자를 찾을 수 없습니다."
                );
                return;
            }

            if (target == sender) {
                sender.sendMessage(
                    "/chat SYSTEM 자기 자신에게는 귓속말을 보낼 수 없습니다."
                );
                return;
            }

            target.sendMessage(
                "/whisper " + sender.name + " " + text
            );

            sender.sendMessage(
                "/whisper_sent " + target.name + " " + text
            );
        }
    }

    // 닉네임으로 참가자를 찾는다.
    private ClientHandler findClient(String name) {

        for (ClientHandler client : clients) {

            if (client.name.equalsIgnoreCase(name)) {
                return client;
            }
        }

        return null;
    }

    // 방장이 참가자를 강퇴한다.
    private void kickPlayer(
        ClientHandler requester,
        String targetName
    ) {

        synchronized (clients) {

            if (!requester.isHost) {
                requester.sendMessage(
                    "/chat SYSTEM 방장만 사용할 수 있습니다."
                );
                return;
            }

            ClientHandler target = findClient(targetName);

            if (target == null) {
                requester.sendMessage(
                    "/chat SYSTEM 강퇴할 참가자를 찾을 수 없습니다."
                );
                return;
            }

            if (target == requester || target.isHost) {
                requester.sendMessage(
                    "/chat SYSTEM 방장 자신은 강퇴할 수 없습니다."
                );
                return;
            }

            target.sendMessage("/kicked 방장에 의해 강퇴되었습니다.");

            target.closeConnection();

            requester.sendMessage(
                "/chat SYSTEM " + target.name + "님을 강퇴했습니다."
            );
        }
    }

    // 서버와 모든 참가자의 연결을 종료한다.
    public void stopServer() {

        running = false;
        gameStarted = false;
        countdownRunning = false;
        countdownNumber++;

        //게임 종료 상태 변경
        currentPhase = "ENDED";

        try {

            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }

            Vector<ClientHandler> copy;

            synchronized (clients) {
                copy = new Vector<>(clients);
            }

            for (ClientHandler client : copy) {
                client.closeConnection();
            }

            System.out.println("게임 서버 종료");

        } catch (IOException e) {
            System.out.println("서버 종료 오류: " + e.getMessage());
        }
    }

    // 게임 오버 또는 연결 종료 플레이어의 순위를 확정한다.
    private void registerElimination(ClientHandler player) {

        synchronized (clients) {

            if (!gameHasStarted ||
                player.gameOver ||
                currentPhase.equals("ENDED")) {
                return;
            }

            player.gameOver = true;
            alivePlayers--;

            if (alivePlayers < 0) {
                alivePlayers = 0;
            }

            // 먼저 탈락한 플레이어일수록 낮은 순위
            player.rank = alivePlayers + 1;

            rankings.add(new RankEntry(player.name, player.rank));

            // 전체 참가자에게 탈락 순위 전달
            broadcast(
                "/rank_update " + player.name + " " + player.rank
            );

            System.out.println(
                player.name + " 탈락 / " + player.rank + "위"
            );

            // 마지막 생존자 1위 확정
            if(alivePlayers == 1){
                for(ClientHandler survivor : clients){
                    // 이미 탈락한  플레이어 제외
                    if(survivor.gameOver) continue;

                    // 마지막 생존자의 순위를 1위로 설정
                    survivor.rank = 1;

                    //최종 순위 목록에 추가
                    rankings.add(
                        new RankEntry(survivor.name, 1)
                    );

                    break;
                }
            }

            // 생존자가 1명 이하이면 게임 종료
            if (alivePlayers <= 1) {
                finishRanking();
            }
        }
    }

    // 최종 순위를 전체 참가자에게 전송
    private void finishRanking() {

        synchronized (clients) {

            if (currentPhase.equals("ENDED")) {
                return;
            }

            Collections.sort(
                rankings,
                Comparator.comparingInt(entry -> entry.rank)
            );

            StringBuilder message =
                new StringBuilder("/rank_result ");

            for (int i = 0; i < rankings.size(); i++) {

                RankEntry entry = rankings.get(i);

                message.append(entry.rank)
                    .append(",")
                    .append(entry.name);

                if (i < rankings.size() - 1) {
                    message.append(";");
                }
            }

            gameStarted = false;
            currentPhase = "ENDED";

            broadcast(message.toString());

            System.out.println("최종 순위 발표");
            System.out.println(message);
        }
    }

    // 게임 오버 요청 처리
    private void gameOver(ClientHandler requester) {

        synchronized (clients) {

            if (!gameStarted ||
                (!currentPhase.equals("BATTLE") &&
                 !currentPhase.equals("REST"))) {
                return;
            }

            registerElimination(requester);

            if (gameStarted && currentPhase.equals("BATTLE")) {
                checkAllPlayersCleared();
            }
        }
    }

    // 게임 오버 화면에서 나가기
    private void leaveGame(ClientHandler requester) {

        synchronized (clients) {

            if (!requester.gameOver) {
                requester.sendMessage(
                    "/chat SYSTEM 게임 오버 후 나갈 수 있습니다."
                );
                return;
            }
            requester.sendMessage("/rank_waiting");
        }
    }

    // [추가] 공격 요청을 처리한다.
    private void attackPlayer(ClientHandler attacker) {

        synchronized (clients) {

            if (!gameStarted ||
                !currentPhase.equals("REST") ||
                attacker.gameOver) {

                attacker.sendMessage(
                    "/chat SYSTEM 공격은 휴식 시간에만 가능합니다."
                );
                return;
            }

            Vector<ClientHandler> targets = new Vector<>();

            for (ClientHandler client : clients) {

                if (client != attacker && !client.gameOver) {
                    targets.add(client);
                }
            }

            if (targets.isEmpty()) {
                return;
            }

            // 무작위 공격 대상 선택
            ClientHandler target = targets.get(random.nextInt(targets.size()));

            // 추가 몬스터 2~3마리
            int extraMonsters = random.nextInt(2) + 2;

            // 대상에게 추가 몬스터 전달
            target.sendMessage("/summon " + extraMonsters);

            attacker.sendMessage(
                "/chat SYSTEM " + target.name +
                "님에게 몬스터 " + extraMonsters +
                "마리를 보냈습니다."
            );
        }
    }

    // [수정] 10초 휴식 시간 시작
    private void startRest() {

        synchronized (clients) {

            if (!gameStarted ||
                !currentPhase.equals("BATTLE")) {
                return;
            }

            // 생존자가 없으면 순위 발표
            if (alivePlayers <= 0) {
                finishRanking();
                return;
            }

            currentPhase = "REST";
            broadcast("/rest");
        }

        Thread restThread = new Thread(() -> {

            try {
                Thread.sleep(REST_TIME * 1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }

            synchronized (clients) {

                if (!running ||
                    !gameStarted ||
                    !currentPhase.equals("REST")) {
                    return;
                }

                // 생존자가 없는 경우 예외 처리
                if (alivePlayers <= 0) {
                    finishRanking();
                    return;
                }

                // 생존한 플레이어의 웨이브 종료 상태만 초기화
                for (ClientHandler client : clients) {

                    if (!client.gameOver) {
                        client.waveCleared = false;
                    }
                }

                currentPhase = "BATTLE";
                broadcast("/next_wave");
            }
        });
        restThread.start();
    }

    // 추가 : 모든 플레이어의 웨이브 종료 여부를 확인한다.
    private void checkAllPlayersCleared() {

        synchronized (clients) {

            if (!gameStarted ||
                !currentPhase.equals("BATTLE")) {
                return;
            }

            boolean hasAlivePlayer = false;

            for (ClientHandler client : clients) {

                // 탈락한 플레이어는 웨이브 확인에서 제외
                if (client.gameOver) {
                    continue;
                }

                hasAlivePlayer = true;

                // 아직 웨이브를 종료하지 않은 플레이어가 있다면 대기
                if (!client.waveCleared) {
                    return;
                }
            }

            // 생존자가 없으면 최종 순위 발표
            if (!hasAlivePlayer || alivePlayers <= 0) {
                finishRanking();
                return;
            }

            // 모든 생존자가 웨이브를 종료했으면 휴식 시간 시작
            startRest();
        }
    }

    // 추가 : 플레이어의 웨이브 종료 요청을 처리한다.
    private void clearWave(ClientHandler requester) {
        synchronized (clients) {
            if (!gameStarted ||
                !currentPhase.equals("BATTLE") ||
                requester.gameOver) {
                return;
            }

            if (requester.waveCleared) {
                return;
            }

            requester.waveCleared = true;
            requester.sendMessage("/waiting");
            checkAllPlayersCleared();
        }
    }

    // 참가자 한 명의 통신을 담당한다.
    class ClientHandler extends Thread {

        private Socket socket;
        private DataInputStream in;
        private DataOutputStream out;

        private String name;
        private boolean isHost;
        private boolean isReady = false;
        private boolean waveCleared = false; // 이번 웨이브 종료 여부
        private boolean gameOver = false; // 게임 오버 여부
        private int rank = 0; // 확정된 순위

        public ClientHandler(
            Socket socket,
            DataInputStream in,
            DataOutputStream out,
            String name,
            boolean isHost
        ) {

            this.socket = socket;
            this.in = in;
            this.out = out;
            this.name = name;
            this.isHost = isHost;
        }

        // 클라이언트의 명령어를 계속 수신한다.
        public void run() {

            try {

                while (true) {

                    String message = in.readUTF();

                    // 명령어와 나머지 내용을 분리한다.
                    String[] data = message.split("\\s+", 2);

                    String command = data[0];

                    String content =
                        data.length > 1 ? data[1] : "";

                    switch (command) {

                        // 일반 채팅
                        case "/chat":

                            if (!content.trim().isEmpty()) {
                                broadcast(
                                    "/chat " + name + " " + content
                                );
                            }
                            break;

                        // 준비 상태 변경
                        case "/ready":

                            synchronized (clients) {

                                if (!gameStarted && !countdownRunning) {
                                    isReady =
                                        Boolean.parseBoolean(content);
                                }
                            }

                            sendPlayerList();
                            break;

                        // 게임 시작 요청
                        case "/start":

                            startCountdown(this);
                            break;

                        // 귓속말
                        case "/whisper":

                            String[] whisperData =
                                content.split("\\s+", 2);

                            if (whisperData.length == 2 &&
                                !whisperData[1].trim().isEmpty()) {

                                whisper(
                                    this,
                                    whisperData[0],
                                    whisperData[1]
                                );
                            }
                            break;

                        // 참가자 강퇴
                        case "/kick":

                            if (!content.trim().isEmpty()) {
                                kickPlayer(this, content.trim());
                            }
                            break;

                        // 게임 중 상태 전송
                        case "/state":

                            if (!content.trim().isEmpty()) {
                                broadcastExcept(
                                    this,
                                    "/state " + name + " " + content
                                );
                            }
                            break;
                        // 웨이브 종료 통보
                        case "/wave_clear":
                            clearWave(this);
                            break;
                        // 공격 요청
                        case "/attack":
                            attackPlayer(this);
                            break;
                        // 게임 오버 통보
                        case "/gameOver":
                            gameOver(this);
                            break;

                        // 게임 오버 화면에서 나가기
                        case "/leaveGame":
                            leaveGame(this);
                            break;
                    }
                }

            } catch (IOException e) {
                System.out.println(name + " 연결 종료");

            } finally {

                synchronized (clients) {

                    clients.remove(this);

                    if (countdownRunning) {

                        countdownRunning = false;
                        countdownNumber++;

                        broadcast(
                            "/countdown_cancel 참가자가 나가서 게임 시작이 취소되었습니다."
                        );
                    }

                    // 게임 시작 이후 연결이 끊기면 탈락 처리
                    if (gameStarted &&
                        !currentPhase.equals("ENDED")) {

                        registerElimination(this);

                    // 남은 생존 플레이어의 웨이브 상태 확인
                    if (gameStarted &&
                        currentPhase.equals("BATTLE")) {
                        checkAllPlayersCleared();
                    }
                }
            }

                closeConnection();

                if (isHost && !gameHasStarted) {

                    stopServer();

                } else if (running) {

                    sendPlayerList();

                    broadcast(
                        "/chat SYSTEM " + name + "님이 퇴장했습니다."
                    );
                }

                // 추가 : 게임 종료 후 마지막 플레이어까지 나가면 서버 종료
                if (gameHasStarted && currentPhase.equals("ENDED")) {
                    synchronized (clients) {
                        if (clients.isEmpty()) {
                            stopServer();
                        }
                    }
                }
            }
        }

        // 참가자에게 메시지를 전송한다.
        public synchronized void sendMessage(String message) {

            try {

                if (!socket.isClosed()) {
                    out.writeUTF(message);
                    out.flush();
                }

            } catch (IOException e) {
                System.out.println(name + " 메시지 전송 실패");
            }
        }

        // 참가자의 연결을 종료한다.
        public void closeConnection() {

            try {

                if (socket != null && !socket.isClosed()) {
                    socket.close();
                }

            } catch (IOException e) {
                System.out.println(name + " 소켓 종료 오류");
            }
        }
    }
}
