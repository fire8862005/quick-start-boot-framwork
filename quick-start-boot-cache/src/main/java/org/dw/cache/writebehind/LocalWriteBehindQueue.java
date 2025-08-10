package org.dw.cache.writebehind;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class LocalWriteBehindQueue {
    private final BlockingQueue<WriteBehindTask> queue = new LinkedBlockingQueue<>();

    public void offer(WriteBehindTask task) {
        queue.offer(task);
    }

    public List<WriteBehindTask> drain(int max) {
        List<WriteBehindTask> list = new ArrayList<>(max);
        queue.drainTo(list, max);
        return list;
    }
}

