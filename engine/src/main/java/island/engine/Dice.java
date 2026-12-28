package island.engine;

import java.util.Random;

/**
 * 게임의 무작위. 시드가 같으면 같은 판이 나온다.
 * 단, 웹판(TeaVM)의 Random 은 nextInt(한도)를 PC 자바와 다르게 계산해서 같은 시드라도 다른 판이 된다.
 * 폰(웹)에서 둔 판의 기록을 콘솔에서 다시 두려면 web 을 켜서 웹판과 똑같이 계산한다. 게임 자체는 켜지 않는다.
 */
public final class Dice {
    private Dice() { }
    /** 콘솔의 기록 재생에서만 켠다 (판을 하나씩 두는 동안) */
    public static volatile boolean web;

    static Random of(long seed) { return web ? new WebRandom(seed) : new Random(seed); }

    /** TeaVM 0.17.1 의 TRandomGenerator.nextInt(int) 와 같은 계산 */
    private static final class WebRandom extends Random {
        WebRandom(long seed) { super(seed); }
        @Override public int nextInt(int bound) {
            if (bound <= 0) throw new IllegalArgumentException("bound");
            int mask = (Integer.highestOneBit(bound) << 1) - 1;
            while (true) { int r = nextInt() & mask; if (r < bound) return r; }
        }
    }
}
