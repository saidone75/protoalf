/*
 * restless-alfresco - Alfresco repository services over gRPC
 * Copyright (C) 2026 Saidone
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License, version 3,
 * as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package org.saidone.restless.client.benchmark;

import lombok.experimental.UtilityClass;
import com.google.protobuf.FieldMask;

import com.google.protobuf.Struct;
import lombok.val;
import org.saidone.restless.api.Node;
import org.saidone.restless.client.AlfrescoGrpcChannels;
import org.saidone.restless.client.AlfrescoGrpcChannelPool;
import org.saidone.restless.client.AuthenticationServiceClient;
import org.saidone.restless.client.ContentServiceClient;
import org.saidone.restless.client.DictionaryServiceClient;
import org.saidone.restless.client.FileFolderServiceClient;
import org.saidone.restless.client.NodeServiceClient;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Opt-in live benchmark; intentionally not named *Test or *IT and never discovers or modifies fixtures. */
@UtilityClass
public final class RepositoryBenchmark {

    private static final FieldMask LISTING_FIELDS = FieldMask.newBuilder().addPaths("name").addPaths("properties").build();

    record Config(String rest, String host, int port, String ca, String authority, String username, String password,
                  List<String> nodes, String folder, List<String> scenarios, List<String> protocols,
                  List<Integer> concurrency, int requests, int warmup, int repetitions, int pageSize,
                  int textChunk, Duration timeout, Path output, String label, int grpcChannels) {
        static Config parse(String[] arguments, Map<String, String> env) {
            val options = new HashMap<String, String>();
            val allowed = Set.of("nodes", "folder", "scenarios", "protocols", "concurrency", "requests",
                    "warmup", "repetitions", "page-size", "text-chunk-bytes", "timeout-seconds", "output", "label", "grpc-channels");
            for (val argument : arguments) {
                String[] parts = argument.replaceFirst("^--", "").split("=", 2);
                if (!argument.startsWith("--") || parts.length != 2 || !allowed.contains(parts[0])
                        || options.putIfAbsent(parts[0], parts[1]) != null) throw new IllegalArgumentException("Unknown, duplicated or malformed benchmark option");
            }
            val rest = env.getOrDefault("BENCH_REST_URL", "http://localhost:8080/alfresco");
            val uri = java.net.URI.create(rest);
            if (!Set.of("http", "https").contains(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getQuery() != null || uri.getFragment() != null) throw new IllegalArgumentException("Invalid BENCH_REST_URL");
            val scenarios = csv(options.getOrDefault("scenarios", "node,list,download"));
            val protocols = csv(options.getOrDefault("protocols", "rest,grpc"));
            if (scenarios.isEmpty() || !Set.of("node", "list", "list-no-count", "download", "text").containsAll(scenarios)
                    || protocols.isEmpty() || !Set.of("rest", "grpc").containsAll(protocols)
                    || (scenarios.contains("text") || scenarios.contains("list-no-count")) && !protocols.contains("grpc")) throw new IllegalArgumentException("Invalid scenarios/protocols");
            val nodes = csv(options.getOrDefault("nodes", ""));
            if (scenarios.stream().anyMatch(s -> !s.equals("list") && !s.equals("list-no-count")) && nodes.isEmpty()) throw new IllegalArgumentException("--nodes is required");
            if (nodes.stream().anyMatch(id -> !id.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,99}"))) throw new IllegalArgumentException("Use bare document IDs in --nodes");
            val password = env.get("BENCH_PASSWORD");
            if (password == null || password.isEmpty()) throw new IllegalArgumentException("Set BENCH_PASSWORD in the environment");
            val concurrency = csv(options.getOrDefault("concurrency", "1,4,8")).stream().map(Integer::parseInt).toList();
            if (concurrency.isEmpty() || concurrency.stream().anyMatch(n -> n < 1 || n > 256)) throw new IllegalArgumentException("Concurrency must be 1..256");
            return new Config(rest, env.getOrDefault("BENCH_GRPC_HOST", "localhost"),
                    integer(env.getOrDefault("BENCH_GRPC_PORT", "9090"), 1, 65535), env.getOrDefault("BENCH_GRPC_CA", ""),
                    env.getOrDefault("BENCH_GRPC_AUTHORITY", ""), env.getOrDefault("BENCH_USERNAME", "mcp"), password,
                    nodes, options.getOrDefault("folder", "-root-"), scenarios, protocols, concurrency,
                    number(options, "requests", 200, 1, 1_000_000), number(options, "warmup", 20, 1, 1_000_000),
                    number(options, "repetitions", 3, 1, 100), number(options, "page-size", 100, 1, 1000),
                    number(options, "text-chunk-bytes", 100_000, 4, 2 * 1024 * 1024),
                    Duration.ofSeconds(number(options, "timeout-seconds", 30, 1, 3600)),
                    Path.of(options.getOrDefault("output", String.format("restless-client/target/benchmark/%s", Instant.now().toString().replace(':', '-')))),
                    options.getOrDefault("label", "warm-cache"), number(options, "grpc-channels", 1, 1, 64));
        }
        private static List<String> csv(String value) {
            if (value.isBlank()) return List.of();
            val values = Arrays.stream(value.split(",", -1)).map(String::strip).toList();
            if (values.stream().anyMatch(String::isEmpty) || Set.copyOf(values).size() != values.size()) throw new IllegalArgumentException("Empty or duplicate list entry");
            return values;
        }
        private static int number(Map<String, String> options, String key, int fallback, int min, int max) {
            return integer(options.getOrDefault(key, String.valueOf(fallback)), min, max);
        }
        private static int integer(String text, int min, int max) {
            val value = Integer.parseInt(text);
            if (value < min || value > max) throw new IllegalArgumentException("Benchmark number out of range");
            return value;
        }
    }

    public static void main(String[] args) throws Exception {
        if (Arrays.asList(args).contains("--help")) {
            System.out.println("""
                    RepositoryBenchmark --nodes=ID[,ID] [--folder=-root-] [--scenarios=node,list,list-no-count,download,text]
                      [--protocols=rest,grpc] [--grpc-channels=1] [--concurrency=1,4,8] [--requests=200] [--warmup=20]
                      [--repetitions=3] [--page-size=100] [--text-chunk-bytes=100000]
                      [--timeout-seconds=30] [--output=DIRECTORY] [--label=warm-cache]
                    Environment: BENCH_PASSWORD (required), BENCH_USERNAME (mcp), BENCH_REST_URL,
                      BENCH_GRPC_HOST, BENCH_GRPC_PORT, BENCH_GRPC_CA, BENCH_GRPC_AUTHORITY.
                    Uses existing fixtures only. Text is gRPC-only; no REST text-extraction equivalence is assumed.
                    See doc/BENCHMARK.md for scope, metrics and cache/transport limitations.
                    """);
            return;
        }
        run(Config.parse(args, System.getenv()));
    }

    static void run(Config config) throws Exception {
        Files.createDirectories(config.output);
        try (val contents = Files.list(config.output)) {
            if (contents.findAny().isPresent()) throw new IllegalArgumentException("Benchmark output directory must be empty");
        }
        val report = new TreeMap<String, Object>();
        val runs = new ArrayList<Map<String, Object>>();
        report.put("schemaVersion", 1); report.put("started", Instant.now().toString());
        report.put("label", config.label); report.put("cacheMode", "warm; preflight and per-cell warmup, no cache reset");
        report.put("java", System.getProperty("java.version")); report.put("os", System.getProperty("os.name"));
        report.put("gitRevision", System.getenv().getOrDefault("BENCH_GIT_REVISION", "unknown"));
        report.put("configuration", Map.ofEntries(Map.entry("restUrl", config.rest), Map.entry("grpcHost", config.host),
                Map.entry("grpcChannels", config.grpcChannels), Map.entry("grpcPort", config.port), Map.entry("grpcTls", !config.ca.isBlank()),
                Map.entry("nodes", config.nodes), Map.entry("folder", config.folder), Map.entry("scenarios", config.scenarios),
                Map.entry("protocols", config.protocols), Map.entry("concurrency", config.concurrency),
                Map.entry("requests", config.requests), Map.entry("warmup", config.warmup), Map.entry("repetitions", config.repetitions),
                Map.entry("pageSize", config.pageSize), Map.entry("textChunkBytes", config.textChunk),
                Map.entry("listingFields", LISTING_FIELDS.getPathsList()),
                Map.entry("timeoutSeconds", config.timeout.toSeconds())));
        report.put("runs", runs);
        AlfrescoGrpcChannelPool pool = null;
        val deadlines = new java.util.concurrent.ScheduledThreadPoolExecutor(1, task -> {
            val thread = new Thread(task, "benchmark-deadline"); thread.setDaemon(true); return thread;
        });
        deadlines.setRemoveOnCancelPolicy(true);
        try (val rest = new BenchmarkRestClient(config.rest, config.timeout);
             val raw = Files.newBufferedWriter(config.output.resolve("samples.csv"), StandardOpenOption.CREATE_NEW)) {
            if (config.protocols.contains("grpc")) {
                if (config.warmup < config.grpcChannels || config.requests < config.grpcChannels)
                    throw new IllegalArgumentException("Warmup and requests must cover every gRPC channel");
                pool = AlfrescoGrpcChannels.createPool(config.host, config.port, config.ca, config.authority, config.grpcChannels);
            }
            val channel = pool == null ? null : pool.primary();
            val tickets = channel == null ? null : new AuthenticationServiceClient(channel, config.username, config.password, config.timeout);
            val nodes = channel == null ? null : new NodeServiceClient(channel, tickets, config.timeout);
            val files = channel == null ? null : new FileFolderServiceClient(channel, tickets, config.timeout);
            val content = pool == null ? null : new ContentServiceClient(pool, tickets, config.timeout);
            val prefixes = new HashMap<String, String>();
            if (config.protocols.contains("grpc")) {
                tickets.ticket();
                for (val model : new DictionaryServiceClient(channel, tickets, config.timeout).getAllModels().getModelsList())
                    for (val namespace : model.getNamespacesList()) prefixes.put(namespace.getUri(), namespace.getPrefix());
            }
            if (config.protocols.contains("rest")) rest.login(config.username, config.password);
            val corpus = new ArrayList<Map<String, Object>>();
            // Preflight checks are outside timed cells and intentionally warm repository caches.
            for (val id : config.nodes) {
                val fixture = new TreeMap<String, Object>();
                fixture.put("id", id);
                if (config.protocols.containsAll(List.of("rest", "grpc"))) {
                    requireEqual(signature(rest.node(id)), signature(nodes.getNode(id), prefixes), "Node identity/type/aspects mismatch");
                }
                if (config.scenarios.contains("download")) {
                    Map<String, Object> reference = null;
                    for (val protocol : config.protocols) {
                        val sink = new Sink(true);
                        if (protocol.equals("rest")) rest.download(id, sink); else content.downloadContent(id, sink);
                        val fingerprint = Map.<String, Object>of("bytes", sink.count, "sha256", sink.hash());
                        if (reference != null) requireEqual(reference, fingerprint, "Binary content mismatch");
                        reference = fingerprint;
                    }
                    fixture.put("binary", reference);
                }
                corpus.add(fixture);
            }
            if ((config.scenarios.contains("list") || config.scenarios.contains("list-no-count")) && config.protocols.containsAll(List.of("rest", "grpc"))) {
                val left = new ArrayList<String>();
                for (val entry : BenchmarkJson.field(rest.list(config.folder, config.pageSize), "entries").getListValue().getValuesList())
                    left.add(listingSignature(BenchmarkJson.child(entry.getStructValue(), "entry")));
                val right = files.list(config.folder, 0, config.pageSize, true, LISTING_FIELDS).getEntriesList().stream().map(RepositoryBenchmark::listingSignature).toList();
                requireEqual(left, right, "Folder page/order mismatch");
            }
            report.put("corpus", corpus);
            raw.write("scenario,protocol,concurrency,repetition,index,latency_ns,units,content_bytes,error\n");
            for (val scenario : config.scenarios) for (int concurrency : config.concurrency) {
                for (int repetition = 1; repetition <= config.repetitions; repetition++) {
                    val order = new ArrayList<>(config.protocols);
                    if (repetition % 2 == 0) Collections.reverse(order);
                    for (val protocol : order) {
                        if ((scenario.equals("text") || scenario.equals("list-no-count")) && protocol.equals("rest")) continue;
                        BenchmarkRunner.Operation operation = index -> {
                            val id = config.nodes.isEmpty() ? "" : config.nodes.get(index % config.nodes.size());
                            return switch (scenario) {
                                case "node" -> {
                                    if (protocol.equals("rest")) rest.node(id); else nodes.getNode(id);
                                    yield new BenchmarkRunner.Work(1, 0);
                                }
                                case "list", "list-no-count" -> {
                                    if (protocol.equals("rest"))
                                        yield new BenchmarkRunner.Work(BenchmarkJson.field(rest.list(config.folder, config.pageSize), "entries").getListValue().getValuesCount(), 0);
                                    val page = files.list(config.folder, 0, config.pageSize, !scenario.equals("list-no-count"), LISTING_FIELDS);
                                    if (scenario.equals("list-no-count") && page.getTotalItems() != -1)
                                        throw new IllegalStateException("Platform did not disable exact counting");
                                    yield new BenchmarkRunner.Work(page.getEntriesCount(), 0);
                                }
                                case "download" -> {
                                    val sink = new Sink(false);
                                    if (protocol.equals("rest")) rest.download(id, sink); else content.downloadContent(id, sink);
                                    yield new BenchmarkRunner.Work(1, sink.count);
                                }
                                case "text" -> {
                                    try (val context = io.grpc.Context.current().withDeadlineAfter(config.timeout.toNanos(), java.util.concurrent.TimeUnit.NANOSECONDS, deadlines)) {
                                        yield context.call(() -> text(content, id, config.textChunk, config.timeout));
                                    }
                                }
                                default -> throw new IllegalStateException();
                            };
                        };
                        val warmup = BenchmarkRunner.run(concurrency, config.warmup, operation);
                        if (warmup.successes() != config.warmup) throw new IllegalStateException(String.format("Warmup failed: %s", warmup.summary().get("errors")));
                        val measured = BenchmarkRunner.run(concurrency, config.requests, operation);
                        val summary = new TreeMap<String, Object>(measured.summary());
                        summary.put("scenario", scenario); summary.put("protocol", protocol);
                        val contentOperation = scenario.equals("download") || scenario.equals("text");
                        summary.put("grpcChannels", protocol.equals("grpc") ? (contentOperation ? config.grpcChannels : 1) : 0);
                        summary.put("concurrency", concurrency); summary.put("repetition", repetition);
                        summary.put("latencyScope", scenario.equals("text") ? "whole document, all text pages" : "whole operation, including body consumption");
                        runs.add(summary);
                        for (val sample : measured.samples()) raw.write(String.format(java.util.Locale.ROOT,
                                "%s,%s,%d,%d,%d,%d,%d,%d,%s%n", scenario, protocol, concurrency, repetition, sample.index(),
                                sample.nanos(), sample.work() == null ? 0 : sample.work().units(), sample.work() == null ? 0 : sample.work().bytes(),
                                sample.error() == null ? "" : sample.error()));
                        raw.flush();
                        Files.writeString(config.output.resolve("report.json"), BenchmarkJson.print(report));
                        System.out.printf(java.util.Locale.ROOT, "%s %s workers=%d run=%d: %.2f successful ops/s, errors=%d%n",
                                scenario, protocol, concurrency, repetition, measured.successes() / measured.seconds(), config.requests - measured.successes());
                    }
                }
            }
            val errors = runs.stream().anyMatch(run -> ((Number) run.get("successes")).longValue() < config.requests);
            report.put("status", errors ? "completed_with_errors" : "completed");
            if (errors) throw new IllegalStateException("Measured requests failed; inspect report.json");
        } catch (Exception e) {
            report.putIfAbsent("status", "aborted"); report.put("failure", BenchmarkRunner.errorCode(e));
            throw e;
        } finally {
            deadlines.shutdownNow();
            report.put("finished", Instant.now().toString());
            Files.writeString(config.output.resolve("report.json"), BenchmarkJson.print(report));
            if (pool != null)
                pool.close();
        }
    }

    static BenchmarkRunner.Work text(ContentServiceClient client, String id, int chunk, Duration timeout) throws Exception {
        long offset = 0;
        val deadline = System.nanoTime() + timeout.toNanos();
        while (true) {
            if (System.nanoTime() >= deadline) throw new java.util.concurrent.TimeoutException("Text document timeout");
            val page = client.getReader(id, true, offset, chunk);
            if (System.nanoTime() >= deadline) throw new java.util.concurrent.TimeoutException("Text document timeout");
            long bytes = page.getContent().getData().size();
            if (!page.getContent().getData().isValidUtf8()) throw new IllegalStateException("Invalid UTF-8 text response");
            offset = Math.addExact(offset, bytes);
            if (!page.getHasMore()) return new BenchmarkRunner.Work(1, offset);
            if (bytes == 0) throw new IllegalStateException("Text pagination did not advance");
        }
    }

    private static String prefixed(String value, Map<String, String> prefixes) {
        val end = value.indexOf('}');
        if (!value.startsWith("{") || end < 0) return value;
        val prefix = prefixes.get(value.substring(1, end));
        return prefix == null ? value : String.format("%s:%s", prefix, value.substring(end + 1));
    }
    private static String listingSignature(Node node) {
        return String.format("%s|%s", node.getNodeRef().substring(node.getNodeRef().lastIndexOf('/') + 1), node.getName());
    }

    private static String listingSignature(Struct node) throws Exception {
        return String.format("%s|%s", BenchmarkJson.text(node, "id"), BenchmarkJson.text(node, "name"));
    }

    private static String signature(Node node, Map<String, String> prefixes) {
        val aspects = new TreeSet<String>();
        node.getAspectsList().stream()
                .filter(aspect -> !aspect.startsWith("{http://www.alfresco.org/model/system/1.0}"))
                .forEach(aspect -> aspects.add(prefixed(aspect, prefixes)));
        return String.format("%s|%s|%s|%s", node.getNodeRef().substring(node.getNodeRef().lastIndexOf('/') + 1), node.getName(), prefixed(node.getType(), prefixes), aspects);
    }
    private static String signature(Struct node) throws Exception {
        val aspects = new TreeSet<String>();
        val values = node.getFieldsMap().get("aspectNames");
        if (values != null) values.getListValue().getValuesList().forEach(value -> aspects.add(value.getStringValue()));
        return String.format("%s|%s|%s|%s", BenchmarkJson.text(node, "id"), BenchmarkJson.text(node, "name"), BenchmarkJson.text(node, "nodeType"), aspects);
    }
    private static void requireEqual(Object left, Object right, String message) {
        if (!left.equals(right)) throw new IllegalStateException(String.format("%s; use a stable corpus and equivalent endpoints/permissions", message));
    }
    static final class Sink extends OutputStream {
        long count;
        private final MessageDigest digest;
        Sink(boolean hashing) throws Exception { digest = hashing ? MessageDigest.getInstance("SHA-256") : null; }
        @Override public void write(int value) { count++; if (digest != null) digest.update((byte) value); }
        @Override public void write(byte[] bytes, int offset, int length) { count += length; if (digest != null) digest.update(bytes, offset, length); }
        String hash() { return HexFormat.of().formatHex(digest.digest()); }
    }
}
