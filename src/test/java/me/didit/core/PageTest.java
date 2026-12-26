package me.didit.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import me.didit.errors.ApiConnectionException;
import me.didit.errors.InternalServerException;
import me.didit.errors.UnexpectedResponseException;
import me.didit.testing.MockTransport;
import me.didit.testing.RecordedRequest;
import org.junit.jupiter.api.Test;

final class PageTest {
  private final MockTransport transport = new MockTransport();

  private Page<Pet> first(String body) {
    transport.respond(200, body);
    ApiClient client =
        new ApiClient(
            ClientOptions.builder()
                .apiKey("k")
                .environment(n -> null)
                .transport(transport)
                .build());
    return client
        .execute(
            ApiRequest.builder("GET", "/v3/pets/")
                .params(Pet.builder().name("ignored").build())
                .queryFields("name")
                .build(),
            RequestOptions.none(),
            Responses.page(Conv.model(Pet::fromJson)))
        .data();
  }

  private static String page(String next, String... names) {
    String results =
        java.util.Arrays.stream(names)
            .map(n -> "{\"name\":\"" + n + "\"}")
            .collect(Collectors.joining(","));
    return "{\"count\":3,\"next\":"
        + next
        + ",\"previous\":null,\"results\":["
        + results
        + "],\"total\":9}";
  }

  @Test
  void iteratesEveryPage() {
    Page<Pet> page =
        first(page("\"https://verification.didit.me/v3/pets/?limit=2&offset=2\"", "a", "b"));
    transport.respond(200, page("null", "c"));
    assertEquals(2, page.results().size());
    assertEquals(3L, page.count().orElseThrow());
    assertTrue(page.previous().isEmpty());
    assertTrue(page.hasNextPage());
    assertEquals(9, page._json().get("total").asInt());
    List<String> names = new ArrayList<>();
    for (Pet pet : page) {
      names.add(pet.name());
    }
    assertEquals(List.of("a", "b", "c"), names);
    RecordedRequest second = transport.requests().get(1);
    assertEquals("/v3/pets/", second.path());
    assertEquals("2", second.query().get("offset").get(0));
    assertEquals("k", second.header("x-api-key"));
    assertTrue(page.toString().contains("results=2"));
  }

  @Test
  void streamsAndAsync() throws Exception {
    Page<Pet> page = first(page("\"/v3/pets/?offset=2\"", "a", "b"));
    transport.respond(200, page("null", "c"));
    assertEquals(
        List.of("a", "b", "c"),
        page.autoPager().stream().map(Pet::name).collect(Collectors.toList()));
    transport.respond(200, page("null", "c"));
    List<String> names = new ArrayList<>();
    page.forEachAsync(p -> names.add(p.name())).get();
    assertEquals(List.of("a", "b", "c"), names);
  }

  @Test
  void lastPage() {
    Page<Pet> page = first(page("null", "a"));
    assertFalse(page.hasNextPage());
    assertThrows(NoSuchElementException.class, page::nextPage);
    assertFalse(first(page("\"\"", "a")).hasNextPage());
    java.util.Iterator<Pet> it = page.iterator();
    it.next();
    assertFalse(it.hasNext());
    assertThrows(NoSuchElementException.class, it::next);
    assertTrue(first("{\"results\":null}").results().isEmpty());
  }

  @Test
  void refusesLinksToOtherOriginsAndLoops() {
    Page<Pet> evil = first(page("\"https://evil.example.com/v3/pets/?offset=2\"", "a"));
    UnexpectedResponseException e = assertThrows(UnexpectedResponseException.class, evil::nextPage);
    assertTrue(e.getMessage().contains("evil.example.com"));
    assertEquals(1, transport.requests().size(), "nothing is sent to another origin");

    Page<Pet> loop = first(page("\"https://verification.didit.me/v3/pets/?name=ignored\"", "a"));
    assertThrows(UnexpectedResponseException.class, loop::nextPage);

    Page<Pet> twoStep = first(page("\"/v3/pets/?offset=2\"", "a"));
    transport.respond(200, page("\"/v3/pets/?offset=2\"", "b"));
    Page<Pet> second = twoStep.nextPage();
    assertThrows(UnexpectedResponseException.class, second::nextPage);

    Page<Pet> badUrl = first(page("\"http://[bad\"", "a"));
    assertThrows(UnexpectedResponseException.class, badUrl::nextPage);
  }

  @Test
  void pagesThatAreNotObjects() throws Exception {
    assertThrows(UnexpectedResponseException.class, () -> first("[1]"));
    Page<Pet> page = first(page("\"/v3/pets/?offset=1\"", "a"));
    transport.respond(200, "[]");
    ExecutionException e = assertThrows(ExecutionException.class, () -> page.nextPageAsync().get());
    assertTrue(e.getCause() instanceof UnexpectedResponseException);
  }

  @Test
  void traversesThousandPagesWithLinearHistoryRetriesAndCycleRejection() throws Exception {
    int totalPages = 1000;
    int failPage = 500;
    List<String> expectedOrder = new ArrayList<>(totalPages);
    byte[][] payloads = new byte[totalPages][];
    for (int i = 0; i < totalPages; i++) {
      String name = "pet-" + i;
      expectedOrder.add(name);
      String next =
          (i + 1 < totalPages)
              ? "\"/v3/pets/?page=" + (i + 1) + "\""
              : "\"/v3/pets/?name=ignored\""; // terminal cycle back to page 0
      payloads[i] = page(next, name).getBytes(StandardCharsets.UTF_8);
    }

    Headers jsonHeaders = MockTransport.headers(Map.of("Content-Type", "application/json"));
    AtomicBoolean failOnce = new AtomicBoolean(false);
    AtomicInteger failAttempts = new AtomicInteger(0);
    AtomicInteger totalRequests = new AtomicInteger(0);
    ExecutorService asyncPool = Executors.newSingleThreadExecutor();
    AtomicBoolean runAsync = new AtomicBoolean(false);

    HttpTransport synthetic =
        request -> {
          totalRequests.incrementAndGet();
          String query = request.uri().getRawQuery();
          int index =
              (query != null && query.startsWith("page="))
                  ? Integer.parseInt(query.substring("page=".length()))
                  : 0;
          if (index == failPage && failOnce.compareAndSet(true, false)) {
            failAttempts.incrementAndGet();
            return CompletableFuture.failedFuture(new IOException("transient failure"));
          }
          TransportResponse response = new TransportResponse(200, jsonHeaders, payloads[index]);
          if (runAsync.get()) {
            return CompletableFuture.supplyAsync(() -> response, asyncPool);
          }
          return CompletableFuture.completedFuture(response);
        };

    try {
      ApiClient client =
          new ApiClient(
              ClientOptions.builder()
                  .apiKey("k")
                  .maxRetries(0)
                  .environment(n -> null)
                  .transport(synthetic)
                  .build());
      Page<Pet> start =
          client
              .execute(
                  ApiRequest.builder("GET", "/v3/pets/")
                      .params(Pet.builder().name("ignored").build())
                      .queryFields("name")
                      .build(),
                  RequestOptions.none(),
                  Responses.page(Conv.model(Pet::fromJson)))
              .data();

      // 1. Two independent iterators interleaved, with a failed fetch retried on iterator 1 and a
      // terminal cycle rejected on both without sending an extra request for page 0.
      Iterator<Pet> it1 = start.autoPager().iterator();
      Iterator<Pet> it2 = start.autoPager().iterator();
      List<String> seen1 = new ArrayList<>(totalPages);
      List<String> seen2 = new ArrayList<>(totalPages);

      failOnce.set(true);
      for (int i = 0; i < totalPages; i++) {
        if (i == failPage) {
          assertThrows(ApiConnectionException.class, it1::hasNext);
          assertEquals(1, failAttempts.get());
        }
        assertTrue(it1.hasNext(), "it1 should have page " + i);
        seen1.add(it1.next().name());
        assertTrue(it2.hasNext(), "it2 should have page " + i);
        seen2.add(it2.next().name());
      }
      assertEquals(expectedOrder, seen1);
      assertEquals(expectedOrder, seen2);

      int requestsBeforeCycle = totalRequests.get();
      UnexpectedResponseException cycle1 =
          assertThrows(UnexpectedResponseException.class, it1::hasNext);
      assertTrue(cycle1.getMessage().contains("already fetched"));
      UnexpectedResponseException cycle2 =
          assertThrows(UnexpectedResponseException.class, it2::hasNext);
      assertTrue(cycle2.getMessage().contains("already fetched"));
      assertEquals(requestsBeforeCycle, totalRequests.get(), "cycle must not issue a request");

      // 2. Independent async consumers (sync completion with failure + retry, then truly async).
      failOnce.set(true);
      List<String> failedAsyncItems = new ArrayList<>();
      ExecutionException failedAsync =
          assertThrows(
              ExecutionException.class,
              () -> start.forEachAsync(p -> failedAsyncItems.add(p.name())).get());
      assertTrue(failedAsync.getCause() instanceof ApiConnectionException);
      assertEquals(failPage, failedAsyncItems.size());

      List<String> retryAsyncItems = new ArrayList<>(totalPages);
      ExecutionException cycleAsync =
          assertThrows(
              ExecutionException.class,
              () -> start.forEachAsync(p -> retryAsyncItems.add(p.name())).get());
      assertTrue(cycleAsync.getCause() instanceof UnexpectedResponseException);
      assertTrue(cycleAsync.getCause().getMessage().contains("already fetched"));
      assertEquals(expectedOrder, retryAsyncItems);

      runAsync.set(true);
      List<String> trueAsyncItems = new ArrayList<>(totalPages);
      ExecutionException trueCycleAsync =
          assertThrows(
              ExecutionException.class,
              () -> start.forEachAsync(p -> trueAsyncItems.add(p.name())).get());
      assertTrue(trueCycleAsync.getCause() instanceof UnexpectedResponseException);
      assertEquals(expectedOrder, trueAsyncItems);
      runAsync.set(false);

      // 3. Linear history growth: exactly 1 insertion per fetched page and 0 set copies during
      // both autoPager and forEachAsync traversals, with failed fetch and cycle adding 0 entries.
      CountingSet iterVisited = new CountingSet("/v3/pets/?name=ignored");
      Iterator<Pet> countedIt = start.autoPager().iterator(iterVisited);
      failOnce.set(true);
      List<String> countedIterNames = new ArrayList<>(totalPages);
      for (int i = 0; i < totalPages; i++) {
        if (i == failPage) {
          int addsBeforeFailure = iterVisited.adds;
          assertThrows(ApiConnectionException.class, countedIt::hasNext);
          assertEquals(addsBeforeFailure, iterVisited.adds, "failed fetch must not record key");
        }
        assertTrue(countedIt.hasNext());
        countedIterNames.add(countedIt.next().name());
      }
      assertEquals(expectedOrder, countedIterNames);
      assertThrows(UnexpectedResponseException.class, countedIt::hasNext);
      assertEquals(totalPages, iterVisited.size());
      assertEquals(totalPages - 1, iterVisited.adds);
      assertEquals(0, iterVisited.copies, "autoPager iterator must not copy history");

      CountingSet asyncVisited = new CountingSet("/v3/pets/?name=ignored");
      List<String> countedAsyncNames = new ArrayList<>(totalPages);
      ExecutionException countedCycle =
          assertThrows(
              ExecutionException.class,
              () -> start.forEachAsync(p -> countedAsyncNames.add(p.name()), asyncVisited).get());
      assertTrue(countedCycle.getCause() instanceof UnexpectedResponseException);
      assertEquals(expectedOrder, countedAsyncNames);
      assertEquals(totalPages, asyncVisited.size());
      assertEquals(totalPages - 1, asyncVisited.adds);
      assertEquals(0, asyncVisited.copies, "forEachAsync must not copy history");

      // 4. Independent public nextPageAsync calls remain reusable and retryable.
      Page<Pet> manual1 = start.nextPageAsync().get();
      Page<Pet> manual2 = start.nextPage();
      assertEquals("pet-1", manual1.results().get(0).name());
      assertEquals("pet-1", manual2.results().get(0).name());
    } finally {
      asyncPool.shutdownNow();
    }
  }

  @Test
  void preservesRetryAfterHttpFailureAndActionErrorInForEachAsync() throws Exception {
    transport.respond(200, page("\"/v3/pets/?offset=2\"", "a"));
    ApiClient client =
        new ApiClient(
            ClientOptions.builder()
                .apiKey("k")
                .maxRetries(0)
                .environment(n -> null)
                .transport(transport)
                .build());
    Page<Pet> firstPage =
        client
            .execute(
                ApiRequest.builder("GET", "/v3/pets/").build(),
                RequestOptions.none(),
                Responses.page(Conv.model(Pet::fromJson)))
            .data();

    // Caller retries the same iterator after a 500 response without tripping cycle detection.
    transport.respond(500, "{\"detail\":\"boom\"}");
    transport.respond(200, page("null", "b"));
    Iterator<Pet> it = firstPage.autoPager().iterator();
    assertEquals("a", it.next().name());
    assertThrows(InternalServerException.class, it::hasNext);
    assertTrue(it.hasNext());
    assertEquals("b", it.next().name());
    assertFalse(it.hasNext());

    // Public nextPage also retries after failure and preserves history across subsequent pages.
    transport.respond(500, "{\"detail\":\"boom\"}");
    transport.respond(200, page("\"/v3/pets/\"", "b"));
    assertThrows(InternalServerException.class, firstPage::nextPage);
    Page<Pet> second = firstPage.nextPage();
    assertEquals("b", second.results().get(0).name());
    assertThrows(
        UnexpectedResponseException.class,
        () -> second.autoPager().iterator().forEachRemaining(p -> {}));

    // Action error on a subsequent page completes forEachAsync exceptionally rather than throwing
    // synchronously, and single-page forEachAsync completes without fetching.
    transport.respond(200, page("null", "b"));
    ExecutionException actionError =
        assertThrows(
            ExecutionException.class,
            () ->
                firstPage
                    .forEachAsync(
                        p -> {
                          if ("b".equals(p.name())) {
                            throw new IllegalStateException("stop");
                          }
                        })
                    .get());
    assertTrue(actionError.getCause() instanceof IllegalStateException);

    Page<Pet> single = first(page("null", "only"));
    List<String> singleItems = new ArrayList<>();
    single.forEachAsync(p -> singleItems.add(p.name())).get();
    assertEquals(List.of("only"), singleItems);
  }

  private static final class CountingSet extends AbstractSet<String> {
    private final Set<String> delegate = new HashSet<>();
    int adds;
    int copies;

    CountingSet(String initial) {
      delegate.add(initial);
    }

    @Override
    public boolean add(String value) {
      adds++;
      return delegate.add(value);
    }

    @Override
    public boolean contains(Object o) {
      return delegate.contains(o);
    }

    @Override
    public int size() {
      return delegate.size();
    }

    @Override
    public Iterator<String> iterator() {
      copies++;
      return delegate.iterator();
    }
  }
}
