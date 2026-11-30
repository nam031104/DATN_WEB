package com.chickenmonitor.service;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class CameraEdgeRelay {
    private final ConcurrentHashMap<String, Node> nodes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Transfer> transfers = new ConcurrentHashMap<>();

    public Job poll(String nodeId) throws InterruptedException {
        var node = nodes.computeIfAbsent(nodeId, ignored -> new Node());
        node.lastSeen = Instant.now();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            long remaining;
            while ((remaining = deadline - System.nanoTime()) > 0) {
                Job job = node.queue.poll(remaining, TimeUnit.NANOSECONDS);
                if (job == null || transfers.containsKey(job.id())) return job;
            }
            return null;
        } finally {
            node.lastSeen = Instant.now();
        }
    }

    public boolean online(String nodeId) {
        Node node = nodeId == null ? null : nodes.get(nodeId);
        return node != null && node.lastSeen.plus(Duration.ofSeconds(45)).isAfter(Instant.now());
    }

    public Transfer request(String nodeId, String path, String range) throws IOException {
        if (!online(nodeId)) throw new IOException("Camera edge is offline");
        var node = nodes.get(nodeId);
        var job = new Job(UUID.randomUUID().toString(), path, range);
        var transfer = new Transfer(nodeId, job, node.queue);
        transfers.put(job.id(), transfer);
        if (!node.queue.offer(job)) {
            transfer.close();
            throw new IOException("Camera edge queue is full");
        }
        return transfer;
    }

    public Transfer claim(String nodeId, String id) {
        Transfer transfer = transfers.get(id);
        return transfer != null && transfer.nodeId.equals(nodeId)
                && transfer.claimed.compareAndSet(false, true) ? transfer : null;
    }

    public record Job(String id, String path, String range) {
    }

    public record Metadata(int status, String contentType, String contentLength,
                           String contentRange, String acceptRanges) {
    }

    private static final class Node {
        private final BlockingQueue<Job> queue = new ArrayBlockingQueue<>(32);
        private volatile Instant lastSeen = Instant.MIN;
    }

    public final class Transfer implements AutoCloseable {
        private final String nodeId;
        private final Job job;
        private final BlockingQueue<Job> queue;
        private final AtomicBoolean claimed = new AtomicBoolean();
        private final PipedInputStream input = new PipedInputStream(65536);
        private final PipedOutputStream output;
        private final CompletableFuture<Metadata> metadata = new CompletableFuture<>();

        private Transfer(String nodeId, Job job, BlockingQueue<Job> queue) throws IOException {
            this.nodeId = nodeId;
            this.job = job;
            this.queue = queue;
            this.output = new PipedOutputStream(input);
        }

        public Metadata await() throws InterruptedException, ExecutionException, TimeoutException {
            return metadata.get(15, TimeUnit.SECONDS);
        }

        public boolean begin(Metadata details) {
            return metadata.complete(details);
        }

        public PipedInputStream input() { return input; }
        public PipedOutputStream output() { return output; }

        @Override
        public void close() throws IOException {
            transfers.remove(job.id(), this);
            queue.remove(job);
            metadata.completeExceptionally(new IOException("Camera request closed"));
            try {
                input.close();
            } finally {
                output.close();
            }
        }
    }
}
