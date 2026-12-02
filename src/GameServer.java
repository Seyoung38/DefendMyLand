import java.io.*;
import java.net.*;
import java.util.Vector;

/**
 * 게임 서버 클래스
 * 방을 만든 컴퓨터에서 실행되며, 참가자들의 접속과 채팅, 준비 상태,
 * 귓속말, 강퇴, 게임 시작 카운트다운을 관리한다.
 */
public class GameServer {

    // 참가자들의 접속을 기다리는 서버 소켓
    private ServerSocket serverSocket;

    // 현재 대기실에 접속한 참가자 목록
    // Vector는 여러 스레드에서 접근할 수 있도록 기본적인 동기화를 제공한다.
    private final Vector<ClientHandler> clients = new Vector<ClientHandler>();

    // 서버가 열려 있는 포트 번호
    private int port;

    // 서버 실행 여부
    private volatile boolean running = true;

    // 실제 게임이 시작되었는지 여부
    private boolean gameStarted = false;

    // 게임 시작 카운트다운이 진행 중인지 여부
    private boolean countdownRunning = false;

    // 이전 카운트다운과 새 카운트다운을 구분하기 위한 번호
    private int countdownNumber = 0;

    public GameServer(int port) {
        this.port = port;
    }

    /** 서버 소켓을 만들고 참가자의 접속을 기다리는 스레드를 실행한다. */
    public void start() throws IOException {
        serverSocket = new ServerSocket(port);

        Thread serverThread = new Thread(() -> {
            System.out.println("게임 서버 실행");
            System.out.println("포트 번호 : " + port);

            while (running) {
                try {
                    // 새로운 참가자의 접속을 기다린다.
                    Socket socket = serverSocket.accept();
                    DataInputStream in = new DataInputStream(socket.getInputStream());
                    DataOutputStream out = new DataOutputStream(socket.getOutputStream());

                    // 접속 직후 클라이언트가 보낸 닉네임을 읽는다.
                    String name = in.readUTF().trim();

                    // 프로토콜에서 구분자로 사용하는 문자는 닉네임에 허용하지 않는다.
                    name = name.replace(",", "")
                               .replace(";", "")
                               .replace("|", "")
                               .trim();

                    // 닉네임이 비어 있거나 형식이 잘못된 경우 입장을 거부한다.
                    if (!isValidName(name)) {
                        out.writeUTF("REJECT|INVALID");
                        out.flush();
                        socket.close();
                        continue;
                    }

                    boolean rejected = false;
                    String rejectMessage = "";

                    // 참가자 목록을 확인하고 등록하는 동안 다른 접속 처리가 끼어들지 않게 한다.
                    synchronized (clients) {
                        if (clients.size() >= 4 || countdownRunning || gameStarted) {
                            rejected = true;
                            rejectMessage = "FULL";
                        } else if (isDuplicateName(name)) {
                            // 대소문자를 구분하지 않고 닉네임 중복을 검사한다.
                            rejected = true;
                            rejectMessage = "REJECT|DUPLICATE";
                        } else {
                            // 가장 먼저 들어온 참가자를 방장으로 지정한다.
                            boolean isHost = clients.isEmpty();
                            ClientHandler client = new ClientHandler(socket, in, out, name, isHost);
                            clients.add(client);
                            client.start();

                            if (isHost) {
                                client.sendMessage("WELCOME|HOST");
                            } else {
                                client.sendMessage("WELCOME|PLAYER");
                            }
                        }
                    }

                    // 입장할 수 없는 경우 이유를 전송한 후 연결을 닫는다.
                    if (rejected) {
                        out.writeUTF(rejectMessage);
                        out.flush();
                        socket.close();
                        continue;
                    }

                    // 새 참가자가 들어왔으므로 모든 참가자에게 목록과 입장 메시지를 보낸다.
                    sendPlayerList();
                    broadcast("CHAT|SYSTEM|" + name + "님이 입장했습니다.");

                } catch (IOException e) {
                    if (running) {
                        System.out.println("서버 오류: " + e.getMessage());
                    }
                }
            }
        });

        serverThread.start();
    }

    /** 닉네임이 사용할 수 있는 형식인지 확인한다. */
    private boolean isValidName(String name) {
        // 한글, 영문, 숫자, 밑줄, 하이픈만 허용하며 1~12자로 제한한다.
        return name != null && name.matches("[가-힣a-zA-Z0-9_-]{1,12}");
    }

    /** 현재 접속한 참가자 중 같은 닉네임이 있는지 확인한다. */
    private boolean isDuplicateName(String name) {
        for (int i = 0; i < clients.size(); i++) {
            if (clients.get(i).name.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    /** 모든 참가자에게 메시지를 전송한다. */
    private void broadcast(String message) {
        synchronized (clients) {
            for (int i = 0; i < clients.size(); i++) {
                clients.get(i).sendMessage(message);
            }
        }
    }

    /** 참가자 이름, 방장 여부, 준비 여부를 모든 클라이언트에게 전송한다. */
    private void sendPlayerList() {
        StringBuilder message = new StringBuilder("STATE|");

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

    /** 최소 인원과 모든 참가자의 준비 상태를 확인한다. */
 // 게임 시작 조건 검사
    private boolean canStart() {

        synchronized (clients) {

            // 방장을 포함하여 최소 2명 이상이어야 한다.
            if (clients.size() < 2) {
                return false;
            }

            // 방장을 제외한 일반 참가자만 준비 상태를 검사한다.
            for (int i = 0; i < clients.size(); i++) {

                ClientHandler client = clients.get(i);

                // 일반 참가자가 준비하지 않았다면 시작할 수 없다.
                if (!client.isHost && !client.isReady) {
                    return false;
                }
            }
        }

        // 인원 조건과 준비 조건을 모두 만족하면 시작 가능
        return true;
    }

    /** 방장이 시작을 요청했을 때 서버에서 카운트다운을 시작한다. */
    private void startCountdown(ClientHandler requester) {
        synchronized (clients) {
            // 방장만 시작할 수 있고, 최소 2명 모두 준비해야 한다.
            if (!requester.isHost || countdownRunning || gameStarted || !canStart()) {
                requester.sendMessage("CHAT|SYSTEM|게임 시작 조건을 확인하세요. (최소 2명, 전원 준비)");
                return;
            }

            countdownRunning = true;
            countdownNumber++;
            final int thisCountdown = countdownNumber;
        
            // 카운트다운은 서버의 별도 스레드에서 진행한다.
            Thread countdownThread = new Thread(() -> {
                for (int count = 5; count >= 1; count--) {
                    synchronized (clients) {
                        // 도중 취소되거나 다른 카운트다운으로 바뀌었다면 종료한다.
                        if (!countdownRunning || thisCountdown != countdownNumber) {
                            return;
                        }

                        // 참가자가 나가거나 준비 상태가 바뀌었다면 시작을 취소한다.
                        if (!canStart()) {
                            countdownRunning = false;
                            broadcast("COUNTDOWN_CANCEL|참가자 상태가 변경되어 시작이 취소되었습니다.");
                            return;
                        }

                        // 5를 먼저 표시하고, 이후 4, 3, 2, 1 순서로 표시한다.
                        broadcast("COUNTDOWN|" + count);
                    }

                    try {
                        // 각 숫자를 1초 동안 보여준다.
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                synchronized (clients) {
                    if (countdownRunning && thisCountdown == countdownNumber && canStart()) {
                        countdownRunning = false;
                        gameStarted = true;
                        broadcast("START");
                    } else if (countdownRunning && thisCountdown == countdownNumber) {
                        countdownRunning = false;
                        broadcast("COUNTDOWN_CANCEL|게임 시작 조건이 충족되지 않았습니다.");
                    }
                }
            });

            countdownThread.start();
        }
    }

    /** 지정한 닉네임의 참가자에게 귓속말을 전달한다. */
    private void whisper(ClientHandler sender, String targetName, String text) {
        synchronized (clients) {
            ClientHandler target = findClient(targetName);

            if (target == null) {
                sender.sendMessage("CHAT|SYSTEM|해당 참가자를 찾을 수 없습니다.");
                return;
            }

            if (target == sender) {
                sender.sendMessage("CHAT|SYSTEM|자기 자신에게는 귓속말을 보낼 수 없습니다.");
                return;
            }

            // 받는 사람과 보낸 사람에게만 메시지를 전송한다.
            target.sendMessage("WHISPER|" + sender.name + "|" + text);
            sender.sendMessage("WHISPER_SENT|" + target.name + "|" + text);
        }
    }

    /** 닉네임으로 참가자를 찾는다. 대소문자는 구분하지 않는다. */
    private ClientHandler findClient(String name) {
        for (int i = 0; i < clients.size(); i++) {
            ClientHandler client = clients.get(i);
            if (client.name.equalsIgnoreCase(name)) {
                return client;
            }
        }
        return null;
    }

    /** 방장이 지정한 참가자를 강퇴한다. */
    private void kickPlayer(ClientHandler requester, String targetName) {
        synchronized (clients) {
            if (!requester.isHost) {
                requester.sendMessage("CHAT|SYSTEM|강퇴 명령어는 방장만 사용할 수 있습니다.");
                return;
            }

            ClientHandler target = findClient(targetName);
            if (target == null) {
                requester.sendMessage("CHAT|SYSTEM|강퇴할 참가자를 찾을 수 없습니다.");
                return;
            }

            if (target == requester || target.isHost) {
                requester.sendMessage("CHAT|SYSTEM|방장 자신은 강퇴할 수 없습니다.");
                return;
            }

            // 강퇴 안내를 먼저 보낸 다음 소켓을 닫아 참가자의 접속을 종료한다.
            target.sendMessage("KICKED|방장에 의해 대기실에서 강퇴되었습니다.");
            target.closeConnection();
            requester.sendMessage("CHAT|SYSTEM|" + target.name + "님을 강퇴했습니다.");
        }
    }

    /** 서버와 접속 중인 모든 참가자의 연결을 종료한다. */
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
                copy = new Vector<ClientHandler>(clients);
            }

            for (int i = 0; i < copy.size(); i++) {
                copy.get(i).closeConnection();
            }

            System.out.println("게임 서버 종료");
        } catch (IOException e) {
            System.out.println("서버 종료 오류: " + e.getMessage());
        }
    }

    /** 참가자 한 명의 통신을 담당하는 내부 스레드 클래스 */
    class ClientHandler extends Thread {

        private Socket socket;
        private DataInputStream in;
        private DataOutputStream out;
        private String name;
        private boolean isHost;
        private boolean isReady = false;

        public ClientHandler(Socket socket, DataInputStream in, DataOutputStream out,
                             String name, boolean isHost) {
            this.socket = socket;
            this.in = in;
            this.out = out;
            this.name = name;
            this.isHost = isHost;
        }

        /** 클라이언트가 보내는 메시지를 계속 읽고 종류에 따라 처리한다. */
        public void run() {
            try {
                while (true) {
                    String message = in.readUTF();

                 // 대기실과 게임 화면 모두에서 일반 채팅을 전달한다.
                    if (message.startsWith("CHAT|")) {
                        String chat = message.substring(5);
                        broadcast("CHAT|" + name + "|" + chat);
                    }
                    // 준비 상태 변경 요청
                    else if (message.startsWith("READY|")) {
                        synchronized (clients) {
                            if (!gameStarted && !countdownRunning) {
                                isReady = Boolean.parseBoolean(message.substring(6));
                            }
                        }
                        sendPlayerList();
                    }
                    // 방장의 게임 시작 요청
                    else if (message.equals("START")) {
                        startCountdown(this);
                    }
                    // 귓속말: WHISPER|받는사람닉네임|메시지
                    else if (message.startsWith("WHISPER|")) {
                        String[] data = message.split("\\|", 3);
                        if (data.length == 3 && !data[2].trim().isEmpty()) {
                            whisper(this, data[1], data[2]);
                        }
                    }
                    // 강퇴: KICK|대상닉네임
                    else if (message.startsWith("KICK|")) {
                        String targetName = message.substring(5).trim();
                        if (!targetName.isEmpty()) {
                            kickPlayer(this, targetName);
                        }
                    }
                }
            } catch (IOException e) {
                System.out.println(name + " 연결 종료");
            } finally {
                synchronized (clients) {
                    clients.remove(this);

                    // 카운트다운 중 참가자가 나가면 카운트다운을 취소한다.
                    if (countdownRunning) {
                        countdownRunning = false;
                        countdownNumber++;
                        broadcast("COUNTDOWN_CANCEL|참가자가 나가서 게임 시작이 취소되었습니다.");
                    }
                }

                closeConnection();

                if (isHost) {
                    // 방장이 나가면 방 자체를 종료한다.
                    stopServer();
                } else if (running) {
                    sendPlayerList();
                    broadcast("CHAT|SYSTEM|" + name + "님이 퇴장했습니다.");
                }
            }
        }

        /** 해당 참가자에게 문자열 메시지를 전송한다. */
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

        /** 해당 참가자의 소켓 연결을 닫는다. */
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
