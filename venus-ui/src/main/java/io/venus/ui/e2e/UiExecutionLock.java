package io.venus.ui.e2e;

import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/** UI 执行全局单飞锁：浏览器内核与回环端口都是独占资源，并发固定为 1（调试与任务执行互斥）。 */
@Component
public class UiExecutionLock {

    private final ReentrantLock lock = new ReentrantLock();

    /** 等待 waitMs 仍拿不到锁返回 false，由调用方抛 7005。 */
    public boolean tryAcquire(long waitMs) {
        try {
            return lock.tryLock(Math.max(0L, waitMs), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public void release() {
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

    public boolean isBusy() {
        return lock.isLocked();
    }
}
