
import java.awt.*;
import java.util.*;
import javax.swing.*;

public class UnitManager {
    // 유닛 이미지의 한 프레임 크기
    private static final int FRAME_SIZE = 64;

	//애니메이션 프레임 개수
	private static final int IDLE_FRAMES = 8;
	private static final int ATTACK_FRAMES = 9;

	//애니메이션 프레임 변경 간격
	private static final int IDLE_DELAY = 4;
	private static final int ATTACK_DELAY = 3;

	// 공격 모션 중 실제 피해가 적용되는 프레임
	private static final int HIT_FRAME = 6;

	// 유닛 최대 강화 레벨
	private static final int MAX_LEVEL = 10;

    private enum UnitType {

    	WARRIOR(
        	"assets/characters/warrior/Warrior-Idle.png",
        	"assets/characters/warrior/Warrior-Attack.png",
        	120,
        	60,
			3
    	),

    	ARCHER(
        	"assets/characters/archer/Archer-Idle.png",
        	"assets/characters/archer/Archer-Attack.png",
        	200,
        	40,
			2
    	);

	    final Image idleSheet;       // 대기 이미지
    	final Image attackSheet;     // 공격 이미지
    	final int attackRange;       // 공격 범위
    	final int attackCooldown;    // 공격 주기
		final int attackPower;          // 공격력

    	UnitType(
        	String idlePath,
        	String attackPath,
        	int attackRange,
        	int attackCooldown,
			int attackPower
    	) {
        	this.idleSheet = new ImageIcon(idlePath).getImage();
        	this.attackSheet = new ImageIcon(attackPath).getImage();
        	this.attackRange = attackRange;
        	this.attackCooldown = attackCooldown;
        	this.attackPower = attackPower;
    	}
	}

	//유닛 한 명의 정보와 애니메이션 상태 관리
	private static class Unit {
		final UnitType type;

		// 유닛의 현재 강화 레벨
		int level = 1;

		// 현재 공격 대상으로 지정된 몬스터
		MonsterManager.Monster target;

		//현재 애니메이션 정보
		int animationFrame = 0;
		int animationTick = 0;

		//공격 상태 및 남은 쿨타임
		boolean attacking = false;
		int cooldown = 0;

		//이미지 좌우 반전 여부
		boolean flip = false;

		Unit(UnitType type){
			this.type = type;
		}

		//유닛의 공격 상태와 애니메이션 갱신
		void update(int x, int y, MonsterManager monsterManager){
			//공격 쿨타임 감소
			if(cooldown > 0){
				cooldown--;
			}

			//공격할 수 있는 상태일 때 몬스터 탐색
			if(!attacking && cooldown == 0 ){
				target = monsterManager.findNearestMonster(
					x,
					y, 
					type.attackRange
				);

				if(target != null){
					attacking = true;
					animationFrame = 0;
					animationTick = 0;

					//몬스터가 왼쪽에 있으면 이미지 반전
					flip = target.x < x;

					//다음 공격까지의 대기 시간 설정
					cooldown = type.attackCooldown;

					return;
				}
			}

			updateAnimation(monsterManager);
		}

		//현재 상태에 맞는 애니메이션 재생
		void updateAnimation(MonsterManager monsterManager){
			int damage = type.attackPower + (level - 1);

			animationTick++;

			int delay = attacking ? ATTACK_DELAY : IDLE_DELAY;

			if(animationTick < delay) return;

			animationTick = 0;
			animationFrame++;

			if(attacking){
				// 타격 프레임에 도달하면 몬스터에게 피해 적용
				if(animationFrame == HIT_FRAME){
					monsterManager.applyDamage(
						target,
						damage
					);

					// 피해 적용 후 공격 대상 초기화
					target = null;
				}
				//공격 모션이 끝나면 대기 상태로 복귀
				if(animationFrame >= ATTACK_FRAMES){
					attacking = false;
					animationFrame = 0;
				}
			}else {
				//대기 모션 반복 재생
				animationFrame %= IDLE_FRAMES;
			}
		}

		//유닛을 이동할 때 진행 중인 공격 모션 취소
		void cancelAttack(){
			attacking = false;
			animationFrame = 0;
			animationTick = 0;
			target = null;
		}
	}

    // units[행][열]에 해당 칸의 유닛 저장
    // 유닛이 없는 칸은 null
    private final Unit[][] units;

    // 현재 비어 있는 칸의 번호 저장
    private final ArrayList<Integer> emptyCells = new ArrayList<>();

    private final Random random = new Random();

    UnitManager(int gridCount) {
        units = new Unit[gridCount][gridCount];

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

        //전사 또는 궁수 중 무작위로 선택
		UnitType type  = random.nextBoolean()
			? UnitType.WARRIOR : UnitType.ARCHER;

		//선택된 종류의 유닛 객체 생성 및 배치
		units[row][col] = new Unit(type);
	}
    // 해당 칸에 유닛이 있는지 확인
    boolean hasUnit(int cell) {
        return cell >= 0
            && cell < units.length * units.length
            && units[cell / units.length][cell % units.length] != null;
    }

	// 지정한 칸에 배치된 유닛의 현재 레벨 반환
	int getLevel(int cell){
		// 유닛이 없는 경우
		if(!hasUnit(cell)) return 0;

		int row = cell / units.length;
		int col = cell % units.length;

		return units[row][col].level;
	}

	// 현재 유닛 레벨에 따른 강화 성공 확률 반환
	int upgradeChance(int cell){
		int level = getLevel(cell);

		// 빈칸 또는 최대 레벨인 경우 강화 불가능
		if(level == 0 || level >= MAX_LEVEL) return 0;

		// 강화 성공 확률 계싼
		return 100 - (10 * level);
	}

	// 지정한 칸의 유닛 강화
	boolean upgrade(int cell){
		int chance = upgradeChance(cell);

		// 유닛이 없는 칸은 강화 불가능
		if(!hasUnit(cell)) return false;

		int roll = random.nextInt(100);

		// 강화 실패
		if(roll >= chance){
			return false;
		}

		int row = cell / units.length;
		int col = cell % units.length;

		// 강화 성공 시 레벨 증가
		units[row][col].level++;

		return true;
	}

	// 지정한 칸의 유닛 폐기
	boolean discard(int cell){
		if(!hasUnit(cell)) return false;

		int row = cell / units.length;
		int col = cell % units.length;

		// 해당 칸의 유닛 제거
		units[row][col] = null;

		// 제거한 위치를 빈칸 목록에 추가
		emptyCells.add(cell);

		return true;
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

	//배치된 모든 유닛의 공격 상태와 애니메이션 갱신
	void updateUnits(
		MonsterManager monsterManager,
		int gridX,
		int gridY,
		int cellSize,
		int draggedCell
	){
		for(int row = 0; row < units.length; row++){
			for(int col = 0; col < units[row].length; col++){
				// 현재 칸에 있는 유닛 가져오기
				Unit unit = units[row][col];

				// 현재 칸의 번호 계산
				int cell = row * units.length + col;

				// 빈칸 또는 드래그 중인 유닛은 제외
				if(unit == null || cell == draggedCell){
					continue;
				}

				// 유닛의 중심 좌표 계산
				int centerX = gridX + col * cellSize + cellSize /2;
				int centerY = gridY + row * cellSize + cellSize /2;

				// 유닛의 공격 상태 및 애니메이션 갱신
				unit.update(centerX, centerY, monsterManager);
			}
		}
	}

	// 드래그를 시작한 유닛의 공격 모션 취소
	void cancelAttack(int cell){
		if(!hasUnit(cell)) return;

		int row = cell / units.length;
		int col = cell % units.length;

		units[row][col].cancelAttack();
	}

    // 지정한 중심 좌표에 유닛 한 명 그리기
    void drawUnit(Graphics g, int cell, int centerX, int centerY) {

		if(!hasUnit(cell)) return;

		//해당 칸의 유닛 객체 가져오기
        Unit unit = units[cell / units.length][cell % units.length];

		// 유닛 이미지의 왼쪽 위 좌표 계산
        int x = centerX - FRAME_SIZE / 2;
        int y = centerY - FRAME_SIZE / 2;

		// 공격 상태에 따라 사용할 이미지 선택
		Image sheet = unit.attacking ? unit.type.attackSheet : unit.type.idleSheet;

		// 현재 애니메이션 프레임의 시작 좌표
		int srcX = unit.animationFrame * FRAME_SIZE;

		// 공격 방향에 따라 이미지 좌우 반전
		int drawLeft = unit.flip ? x + FRAME_SIZE : x;
		int drawRight = unit.flip ? x : x + FRAME_SIZE;

        g.drawImage(
            sheet,
            drawLeft,
            y,
        	drawRight,
            y + FRAME_SIZE,
        	srcX,
            0,
            srcX + FRAME_SIZE,
            FRAME_SIZE,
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

	//선택한 유닛의 공격 범위를 원으로 표시
	void drawAttackRange(
		Graphics g,
		int cell,
		int centerX,
		int centerY
	){
		if(!hasUnit(cell)) return;

		Unit unit = units[cell / units.length][cell % units.length];

		int range = unit.type.attackRange;

		Graphics2D g2d = (Graphics2D) g.create();

		try {
			// 공격 범위 내부 색상
			g2d.setColor(new Color(70, 180, 255,50));

			g2d.fillOval(
				centerX - range,
				centerY - range,
				range * 2,
				range *2
			);

			// 공격 범위 테두리
			g2d.setColor(new Color(80, 180, 255, 200));
			g2d.setStroke(new BasicStroke(2));

			g2d.drawOval(
				centerX - range,
				centerY - range,
				range * 2,
				range * 2
			);
		}finally{
			g2d.dispose();
		}
	}

	// 배치된 모든 유닛 정보를 문자열에 추가
	void appendState(StringBuilder data){
		for(int cell = 0; cell < units.length * units.length; cell++){
			if(!hasUnit(cell)) continue;

			Unit unit = units[cell / units.length][cell % units.length];

			data.append(";U,")
				.append(cell).append(',')
				.append(unit.type).append(',')
				.append(unit.level).append(',')
				.append(unit.attacking).append(',')
				.append(unit.animationFrame).append(',')
				.append(unit.flip);
		}
	}

	// 상대방 유닛 정보를 미리보기용 객체로 복원
	void readUnit(String[] data) {
		int cell = Integer.parseInt(data[1]);

		// 잘못된 칸 번호 및 중복 배치 검사
		if(!emptyCells.remove(Integer.valueOf(cell))){
			throw new IllegalArgumentException();
		}

		Unit unit = new Unit(UnitType.valueOf(data[2]));

		unit.level = Integer.parseInt(data[3]);
		unit.attacking = Boolean.parseBoolean(data[4]);
		unit.animationFrame = Integer.parseInt(data[5]);
		unit.flip = Boolean.parseBoolean(data[6]);

		//프레임 범위 검사
		int count = unit.attacking ? ATTACK_FRAMES : IDLE_FRAMES;

		if(unit.level < 1 || unit.level > MAX_LEVEL ||
			unit.animationFrame < 0 || unit.animationFrame >= count){
			throw new IllegalArgumentException();
		}

		units[cell / units.length][cell % units.length] = unit;
	}
}
