package island.gdx;

import java.util.ArrayDeque;

/**
 * 시작 화면 → 게임 스레드로 "이 설정으로 시작" 을 넘기는 작은 대기열.
 * java.util.concurrent 를 쓰지 않는 이유: 웹(TeaVM) 빌드에 LinkedBlockingQueue 가 없어서.
 * synchronized + wait/notify 는 PC/안드로이드/웹 모두에서 돈다.
 */
final class StartQueue<T> {
    private final ArrayDeque<T> items = new ArrayDeque<>();

    synchronized void offer(T t) { items.addLast(t); notifyAll(); }

    synchronized T take() throws InterruptedException {
        while (items.isEmpty()) wait();
        return items.removeFirst();
    }
}
