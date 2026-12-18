import java.io.*;
import java.net.*;

/**
 * 게임 클라이언트 클래스
 * 서버에 접속하고 서버로 메시지를 보내거나 서버의 메시지를 받는다.
 */
public class GameClient {

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;

    private GameListener listener;

    // 연결이 종료되었는지 확인하는 변수
    private volatile boolean closed = false;

    /**
     * 서버에 접속하고 닉네임을 전달한 뒤
     * 서버 메시지를 수신하는 스레드를 실행한다.
     */
    public void connect(
        String ip,
        int port,
        String name,
        GameListener listener
    ) throws IOException {

        this.listener = listener;
        closed = false;

        // 서버에 접속
        socket = new Socket(ip, port);

        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());

        // 접속 직후 닉네임을 서버에 전달
        out.writeUTF(name);
        out.flush();

        // 서버 메시지를 계속 수신하는 스레드
        Thread receiveThread = new Thread(() -> {

            try {

                while (!closed) {

                    String message = in.readUTF();

                    // 수신한 메시지를 대기실에 전달
                    if (this.listener != null) {
                        this.listener.onMessage(message);
                    }
                }

            } catch (IOException e) {

                // 사용자가 직접 연결을 종료한 경우는 제외
                if (!closed && this.listener != null) {
                    this.listener.onDisconnected(
                        "서버 연결이 종료되었습니다."
                    );
                }
            }
        });

        receiveThread.start();
    }

    /**
     * 서버로 문자열 메시지를 전송하는 공통 메서드
     */
    public synchronized void send(String message) {

        try {

            if (out != null && !closed) {

                out.writeUTF(message);
                out.flush();
            }

        } catch (IOException e) {

            System.out.println(
                "메시지 전송 실패: " + e.getMessage()
            );
        }
    }

    /**
     * 일반 채팅 메시지 전송
     * 예시: /chat 안녕하세요
     */
    public void sendChat(String message) {
        send("/chat " + message);
    }

    /**
     * 준비 상태 변경
     * 예시: /ready true
     */
    public void setReady(boolean ready) {
        send("/ready " + ready);
    }

    /**
     * 방장에게 게임 시작 요청
     * 예시: /start
     */
    public void startGame() {
        send("/start");
    }

    /**
     * 귓속말 전송
     * 예시: /whisper 홍길동 안녕하세요
     */
    public void sendWhisper(String targetName, String message) {
        send("/whisper " + targetName + " " + message);
    }

    /**
     * 참가자 강퇴 요청
     * 예시: /kick 홍길동
     */
    public void kickPlayer(String targetName) {
        send("/kick " + targetName);
    }

    /**
     * 게임 중 플레이어 상태 전송
     * 예시: /state 플레이어상태정보
     *
     * 서버는 이 메시지를 보낸 사람을 제외한
     * 나머지 참가자에게 전달한다.
     */
    public void sendGameState(String state) {
        send("/state " + state);
    }

    // 웨이브 종료 통보
    public void sendWaveClear() {
        send("/wave_clear");
    }

    // 플레이어 게임 오버 통보
    public void sendGameOver() {
        send("/gameOver");
    }

    // 게임 오버 화면에서 나가기 및 최종 순위 대기 요청
    public void sendLeaveGame() {
        send("/leaveGame");
    }

    /**
     * 서버 연결 종료
     */
    public void close() {

        closed = true;

        try {

            if (socket != null && !socket.isClosed()) {
                socket.close();
            }

        } catch (IOException e) {

            System.out.println(
                "연결 종료 오류: " + e.getMessage()
            );
        }
    }

    /**
     * 서버에서 받은 메시지를 대기실에 전달하기 위한 인터페이스
     */
    public interface GameListener {

        void onMessage(String message);

        void onDisconnected(String message);
    }
}