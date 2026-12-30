package com.claimbridge.intake.batch;

import com.claimbridge.duplicate.ClaimInProgressException;
import com.claimbridge.duplicate.DuplicateCheckProperties;
import com.claimbridge.outcome.EventNotPublishedException;
import com.claimbridge.support.CorrelationId;
import java.util.List;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.dataformat.csv.CsvConstants;
import org.apache.camel.dataformat.csv.CsvDataFormat;
import org.springframework.stereotype.Component;

@Component
public class BatchIntakeRoutes extends RouteBuilder {

    private static final String FILE_NAME = "claimbridge.batchFile";

    private final DuplicateCheckProperties duplicateCheck;
    private final BatchSummaryRepository summaries;

    public BatchIntakeRoutes(DuplicateCheckProperties duplicateCheck, BatchSummaryRepository summaries) {
        this.duplicateCheck = duplicateCheck;
        this.summaries = summaries;
    }

    @Override
    public void configure() {
        long retryDelay = duplicateCheck.retryDelay().toMillis();
        onException(ClaimInProgressException.class)
                .maximumRedeliveries((int) (duplicateCheck.lease().toMillis() / retryDelay) + 2)
                .redeliveryDelay(retryDelay)
                .retryAttemptedLogLevel(LoggingLevel.INFO);

        CsvDataFormat brokerCsv = new CsvDataFormat();
        brokerCsv.setDelimiter(';');
        brokerCsv.setUseMaps(true);
        brokerCsv.setCaptureHeaderRecord(true);

        onException(EventNotPublishedException.class)
                .handled(true)
                .to("direct:dead-letter");

        onException(InvalidBatchFileException.class)
                .logStackTrace(false)
                .logExhausted(false)
                .log(LoggingLevel.WARN, "Broker file ${header.CamelFileName} rejected: ${exception.message}");

        from("file:{{claimbridge.intake.inbox}}?antInclude=*.csv&antFilterCaseSensitive=false&charset=UTF-8"
                + "&move=.done&moveFailed=.error&readLock=changed&readLockCheckInterval=500")
                .routeId("batch-intake")
                .onCompletion().onFailureOnly().modeBeforeConsumer()
                    .process(this::writeFailedSummary)
                .end()
                .setProperty(FILE_NAME, header(Exchange.FILE_NAME))
                .log("Reading broker file ${header.CamelFileName}")
                .process(BatchIntakeRoutes::stripByteOrderMark)
                .unmarshal(brokerCsv)
                .process(BatchIntakeRoutes::checkHeader)
                .split(body(), new OutcomeCountStrategy())
                    .bean(BrokerCsvMapper.class, "toClaim")
                    .process(CorrelationId::apply)
                    .to("direct:validation")
                .end()
                .process(this::writeSummary)
                .log("Broker file ${exchangeProperty." + FILE_NAME + "} done: ${body}");
    }

    private void writeFailedSummary(Exchange exchange) {
        Exception failure = exchange.getException() != null
                ? exchange.getException() : exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
        summaries.failed(exchange.getProperty(FILE_NAME, String.class), String.valueOf(failure));
    }

    private void writeSummary(Exchange exchange) {
        BatchCounts counts = exchange.getMessage().getBody(BatchCounts.class);
        summaries.done(exchange.getProperty(FILE_NAME, String.class), counts == null ? BatchCounts.none() : counts);
    }

    private static void stripByteOrderMark(Exchange exchange) {
        String content = exchange.getMessage().getBody(String.class);
        if (content != null && content.startsWith("\uFEFF")) {
            exchange.getMessage().setBody(content.substring(1));
        }
    }

    private static void checkHeader(Exchange exchange) {
        List<?> header = exchange.getMessage().getHeader(CsvConstants.HEADER_RECORD, List.class);
        if (header == null || !header.containsAll(BrokerCsvMapper.COLUMNS)) {
            throw new InvalidBatchFileException("expected columns " + BrokerCsvMapper.COLUMNS + " but got " + header);
        }
    }
}
