package com.udacity.webcrawler;

import com.udacity.webcrawler.json.CrawlResult;
import com.udacity.webcrawler.parser.PageParser;
import com.udacity.webcrawler.parser.PageParserFactory;

import javax.inject.Inject;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;
import java.util.regex.Pattern;

final class ParallelWebCrawler implements WebCrawler {

  private final Clock clock;
  private final Duration timeout;
  private final int popularWordCount;
  private final int maxDepth;
  private final List<Pattern> ignoredUrls;
  private final ForkJoinPool pool;
  private final PageParserFactory parserFactory;

  @Inject
  ParallelWebCrawler(
          Clock clock,
          @Timeout Duration timeout,
          @PopularWordCount int popularWordCount,
          @MaxDepth int maxDepth,
          @IgnoredUrls List<Pattern> ignoredUrls,
          @TargetParallelism int threadCount,
          PageParserFactory parserFactory) {

    this.clock = clock;
    this.timeout = timeout;
    this.popularWordCount = popularWordCount;
    this.maxDepth = maxDepth;
    this.ignoredUrls = ignoredUrls;
    this.parserFactory = parserFactory;
    this.pool = new ForkJoinPool(Math.min(threadCount, getMaxParallelism()));
  }

  @Override
  public CrawlResult crawl(List<String> startingUrls) {

    if (startingUrls.isEmpty() || maxDepth == 0) {
      return new CrawlResult.Builder()
              .setUrlsVisited(0)
              .setWordCounts(Collections.emptyMap())
              .build();
    }

    Instant deadline = clock.instant().plus(timeout);
    Set<String> visitedUrls = new ConcurrentSkipListSet<>();
    Map<String, Integer> wordCounts = new ConcurrentHashMap<>();

    pool.invoke(new CrawlTask(
            startingUrls,
            deadline,
            visitedUrls,
            wordCounts,
            1));

    if (visitedUrls.isEmpty()) {
      return new CrawlResult.Builder()
              .setUrlsVisited(0)
              .setWordCounts(Collections.emptyMap())
              .build();
    }

    return new CrawlResult.Builder()
            .setUrlsVisited(visitedUrls.size())
            .setWordCounts(WordCounts.sort(wordCounts, popularWordCount))
            .build();
  }

  private class CrawlTask extends RecursiveAction {

    private final List<String> urls;
    private final Instant deadline;
    private final Set<String> visitedUrls;
    private final Map<String, Integer> wordCounts;
    private final int depth;

    CrawlTask(
            List<String> urls,
            Instant deadline,
            Set<String> visitedUrls,
            Map<String, Integer> wordCounts,
            int depth) {

      this.urls = urls;
      this.deadline = deadline;
      this.visitedUrls = visitedUrls;
      this.wordCounts = wordCounts;
      this.depth = depth;
    }

    @Override
    protected void compute() {

      if (clock.instant().isAfter(deadline) || depth > maxDepth) {
        return;
      }

      List<CrawlTask> subtasks = new ArrayList<>();

      for (String url : urls) {

        if (ignoredUrls.stream().anyMatch(p -> p.matcher(url).matches())) {
          continue;
        }

        if (!visitedUrls.add(url)) {
          continue;
        }

        PageParser.Result result = parserFactory.get(url).parse();

        result.getWordCounts().forEach(
                (word, count) -> wordCounts.merge(word, count, Integer::sum));

        if (!result.getLinks().isEmpty()) {
          subtasks.add(new CrawlTask(
                  result.getLinks(),
                  deadline,
                  visitedUrls,
                  wordCounts,
                  depth + 1));
        }
      }

      invokeAll(subtasks);
    }
  }

  @Override
  public int getMaxParallelism() {
    return Runtime.getRuntime().availableProcessors();
  }
}
