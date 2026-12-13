
import java.io.*;
import java.net.*;
import java.util.Vector;

public class GameServer {

    private ServerSocket serverSocket;
    private final Vector<ClientHandler> clients = new Vector<>();

    private int port;
    private volatile boolean running = true;
    private boolean gameStarted = false;
    private boolean countdownRunning = false;
    private int countdownNumber = 0;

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
                            countdownRunning || gameStarted) {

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
        countdownRunning = false;
        countdownNumber++;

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

    // 참가자 한 명의 통신을 담당한다.
    class ClientHandler extends Thread {

        private Socket socket;
        private DataInputStream in;
        private DataOutputStream out;

        private String name;
        private boolean isHost;
        private boolean isReady = false;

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
                }

                closeConnection();

                if (isHost) {

                    stopServer();

                } else if (running) {

                    sendPlayerList();

                    broadcast(
                        "/chat SYSTEM " + name + "님이 퇴장했습니다."
                    );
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
