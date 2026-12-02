import java.io.*;
import java.net.*;

/**
 * 게임 클라이언트 클래스
 * 대기실에서 서버에 접속하고, 서버로 메시지를 보내거나 서버의 메시지를 받는다.
 */
public class GameClient {

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private GameListener listener;

    // 연결을 닫았는지 확인하는 변수
    private volatile boolean closed = false;

    /** 서버에 접속하고 닉네임을 전달한 뒤 메시지 수신 스레드를 시작한다. */
    public void connect(String ip, int port, String name, GameListener listener) throws IOException {
        this.listener = listener;

        // 입력받은 IP와 포트로 서버에 접속한다.
        socket = new Socket(ip, port);
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());

        // 서버는 처음 전달받은 문자열을 참가자 닉네임으로 사용한다.
        out.writeUTF(name);
        out.flush();

        // 서버의 메시지를 계속 받기 위한 별도 스레드
        Thread receiveThread = new Thread(() -> {
            try {
                while (!closed) {
                    String message = in.readUTF();

                    // 받은 메시지를 대기실 화면에 전달한다.
                    if (this.listener != null) {
                        this.listener.onMessage(message);
                    }
                }
            } catch (IOException e) {
                // 사용자가 직접 나간 경우에는 연결 종료 알림을 다시 띄우지 않는다.
                if (!closed && this.listener != null) {
                    this.listener.onDisconnected("서버 연결이 종료되었습니다.");
                }
            }
        });

        receiveThread.start();
    }

    /** 서버로 문자열 메시지를 전송하는 공통 메서드 */
    public synchronized void send(String message) {
        try {
            if (out != null && !closed) {
                out.writeUTF(message);
                out.flush();
            }
        } catch (IOException e) {
            System.out.println("메시지 전송 실패: " + e.getMessage());
        }
    }

    /** 일반 채팅 메시지를 서버로 전송한다. */
    public void sendChat(String message) {
        send("CHAT|" + message);
    }

    /** 준비 상태를 서버에 전달한다. */
    public void setReady(boolean ready) {
        send("READY|" + ready);
    }

    /** 방장에게 게임 시작을 요청한다. 실제 시작 조건은 서버가 검사한다. */
    public void startGame() {
        send("START");
    }

    /** 특정 참가자에게 귓속말을 보내도록 서버에 요청한다. */
    public void sendWhisper(String targetName, String message) {
        send("WHISPER|" + targetName + "|" + message);
    }

    /** 방장이 특정 참가자를 강퇴하도록 서버에 요청한다. */
    public void kickPlayer(String targetName) {
        send("KICK|" + targetName);
    }

    /** 서버 연결을 종료한다. */
    public void close() {
        closed = true;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            System.out.println("연결 종료 오류: " + e.getMessage());
        }
    }

    /** 서버에서 받은 메시지를 대기실에 알려주기 위한 인터페이스 */
    public interface GameListener {
        void onMessage(String message);
        void onDisconnected(String message);
    }
}
