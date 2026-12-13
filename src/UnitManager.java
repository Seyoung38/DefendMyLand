
import java.awt.*;
import java.util.*;
import javax.swing.*;

public class UnitManager {
    // 유닛 이미지의 한 프레임 크기
    private static final int Frame_Size = 64;

    // 유닛 종류별 대기 이미지
    private enum UnitType {
        WARRIOR("assets/characters/warrior/Warrior-Idle.png"),
        ARCHER("assets/characters/archer/Archer-Idle.png");

        final Image idleSheet;

        UnitType(String path) {
            idleSheet = new ImageIcon(path).getImage();
        }
    }

    // units[행][열]에 해당 칸의 유닛 저장
    // 유닛이 없는 칸은 null
    private final UnitType[][] units;

    // 현재 비어 있는 칸의 번호 저장
    private final ArrayList<Integer> emptyCells = new ArrayList<>();

    private final Random random = new Random();

    UnitManager(int gridCount) {
        units = new UnitType[gridCount][gridCount];

        // 처음에는 모든 칸이 비어 있음
        for (int cell = 0; cell < gridCount * gridCount; cell++) {
            emptyCells.add(cell);
        }
    }

    // 모든 칸에 유닛이 배치되었는지 확인
    boolean isFull() {
        return emptyCells.isEmpty();
    }

    // 빈칸 중 무작위 위치에 유닛 소환
    void summon() {
        if (isFull()) return;

        // 빈칸 목록에서 무작위 위치 선택
        int cell = emptyCells.remove(random.nextInt(emptyCells.size()));

        int row = cell / units.length;
        int col = cell % units.length;

        // 전사 또는 궁수 중 무작위로 선택
        units[row][col] = random.nextBoolean()
            ? UnitType.WARRIOR
            : UnitType.ARCHER;
    }

    // 해당 칸에 유닛이 있는지 확인
    boolean hasUnit(int cell) {
        return cell >= 0
            && cell < units.length * units.length
            && units[cell / units.length][cell % units.length] != null;
    }

    // 출발 칸의 유닛을 빈 도착 칸으로 이동
    void moveUnit(int from, int to) {
        if (!hasUnit(from)) return;

        // 도착 칸이 빈칸 목록에 있어야 이동 가능
        if (!emptyCells.remove(Integer.valueOf(to))) return;

        int size = units.length;

        // 도착 칸에 유닛 배치
        units[to / size][to % size] = units[from / size][from % size];

        // 출발 칸 비우기
        units[from / size][from % size] = null;

        // 출발 칸을 다시 빈칸 목록에 추가
        emptyCells.add(from);
    }

    // 지정한 중심 좌표에 유닛 한 명 그리기
    void drawUnit(Graphics g, int cell, int centerX, int centerY) {
        UnitType unit = units[cell / units.length][cell % units.length];

        int x = centerX - Frame_Size / 2;
        int y = centerY - Frame_Size / 2;

        g.drawImage(
            unit.idleSheet,
            x,
            y,
            x + Frame_Size,
            y + Frame_Size,
            0,
            0,
            Frame_Size,
            Frame_Size,
            null
        );
    }

    // 보드에 배치된 모든 유닛 그리기
    void drawUnits(
        Graphics g,
        int gridx,
        int gridy,
        int cellSize,
        int draggedCell
    ) {
        for (int row = 0; row < units.length; row++) {
            for (int col = 0; col < units[row].length; col++) {
                int cell = row * units.length + col;

                // 빈칸이거나 현재 드래그 중인 유닛이면 건너뜀
                if (units[row][col] == null || cell == draggedCell) {
                    continue;
                }

                int centerX = gridx + col * cellSize + cellSize / 2;
                int centerY = gridy + row * cellSize + cellSize / 2;

                drawUnit(g, cell, centerX, centerY);
            }
        }
    }
}
