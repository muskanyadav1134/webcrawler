package com.udacity.webcrawler.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Writes a {@link CrawlResult} to JSON.
 */
public final class CrawlResultWriter {

  private final CrawlResult result;

  public CrawlResultWriter(CrawlResult result) {
    this.result = Objects.requireNonNull(result);
  }

  /**
   * Writes the crawl result to the given file path.
   */
  public void write(Path path) {
    Objects.requireNonNull(path);

    try (Writer writer = Files.newBufferedWriter(path)) {
      write(writer);
    } catch (IOException e) {
      throw new RuntimeException("Failed to write crawl result", e);
    }
  }

  /**
   * Writes the crawl result to the given writer.
   */
  public void write(Writer writer) {
    Objects.requireNonNull(writer);

    ObjectMapper mapper = new ObjectMapper();

    mapper.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);

    try {
      mapper.writeValue(writer, result);
    } catch (IOException e) {
      throw new RuntimeException("Failed to write crawl result", e);
    }
  }
}
