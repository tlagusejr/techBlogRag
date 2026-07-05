package techblograg.demo.rag.generator;

import techblograg.demo.domain.article.ArticleChunk;

import java.util.List;

public interface AnswerGenerator {
    String generate(String query, List<ArticleChunk> context);
}