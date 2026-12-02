import java.awt.*;
import java.util.*;
import javax.swing.*;

public class UnitManager {
	//유닛 크기
	private static final int Frame_Size = 64;
	
	//유닛 종류별로 대기 이미지를 한 번만 불러옴
	private enum UnitType{
		WARRIOR("assets/characters/warrior/Warrior-Idle.png"),
		ARCHER("assets/characters/archer/Archer-Idle.png");
		
		final Image idleSheet;
		
		UnitType(String path){
			idleSheet = new ImageIcon(path).getImage();
		}
	}
	
	//units[행][열]에 해당 칸의 유닛을 저장, 빈칸은 null
	private final UnitType[][] units;
	private final ArrayList<Integer> emptyCells = new ArrayList<>();
	private final Random random = new Random();
	
	UnitManager(int gridCount){
		units = new UnitType[gridCount][gridCount];
		
		for(int cell = 0; cell < (gridCount * gridCount); cell++) {
			emptyCells.add(cell);
		}
	}
	
	boolean isFull() {
		return emptyCells.isEmpty();
	}
	
	void summon() {
		if (isFull()) return;
		
		//빈칸 목록에서 무작위 위치를 뽑는다
		int cell = emptyCells.remove(random.nextInt(emptyCells.size()));
		int row = cell / units.length;
		int col = cell % units.length;
		
		units[row][col] = random.nextBoolean()? UnitType.WARRIOR : UnitType.ARCHER;
	}
	
	//해당 칸에 잡을 수 있는 유닛이 있는지 확인
	boolean hasUnit(int cell) {
		return cell >= 0 && cell < units.length * units.length
				&& units[cell / units.length][cell % units.length] != null; 
	}
	
	//출발 칸의 유닛을 빈 도착 칸으로 옮긴다
	void moveUnit(int from, int to) {
		if(!hasUnit(from)) return;
		
		//도착 칸이 빈칸 목록에 있어야 이동할 수 있다.
		if(!emptyCells.remove(Integer.valueOf(to))) return;
		
		int size = units.length;
		units[to / size][to % size] = units[from / size][from % size];
		units[from / size][from % size] = null;
		emptyCells.add(from);
	}
	
	//유닛 한 명을 지정한 중심 좌표에 그린다
	void drawUnit(Graphics g, int cell, int centerX, int centerY) {
		UnitType unit = units[cell / units.length][cell % units.length];
		int x = centerX - Frame_Size / 2;
		int y = centerY - Frame_Size / 2;
		
		g.drawImage(unit.idleSheet, x, y , x + Frame_Size, y + Frame_Size,
				0, 0, Frame_Size, Frame_Size, null);
	}
	
	//잡고 있는 유닛은 마우스 위치에 따로 그리므로 여기서는 건너뛴다.
	void drawUnits(Graphics g, int gridx, int gridy, int cellSize, int draggedCell) {
		int margin = (cellSize - Frame_Size) / 2;
		
		for(int row = 0; row < units.length; row++) {
			for(int col = 0; col < units[row].length; col++) {
				int cell = row * units.length + col;
	            if (units[row][col] == null || cell == draggedCell) continue;

	            int centerX = gridx + col * cellSize + cellSize / 2;
	            int centerY = gridy + row * cellSize + cellSize / 2;
	            drawUnit(g, cell, centerX, centerY);
			}
		}
	}
}
