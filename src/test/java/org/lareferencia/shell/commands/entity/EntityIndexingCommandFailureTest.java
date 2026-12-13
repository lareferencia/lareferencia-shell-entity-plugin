package org.lareferencia.shell.commands.entity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lareferencia.core.entity.indexing.elastic.ElasticPageResult;
import org.lareferencia.core.entity.indexing.service.IEntityIndexer;
import org.lareferencia.core.entity.services.EntityLoadingMonitorService;
import org.lareferencia.core.entity.workers.EntityIndexingWorker;
import org.springframework.context.ApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EntityIndexingCommandFailureTest {
    @Test void writesTheOperatorReportBeforePropagatingCommandFailure(@TempDir Path directory) throws Exception {
        var command = new EntityIndexingCommands();
        command.applicationContext = mock(ApplicationContext.class);
        command.entityMonitorService = new EntityLoadingMonitorService();
        String bean = directory.resolve("elastic").toString();
        when(command.applicationContext.getBeanNamesForType(IEntityIndexer.class)).thenReturn(new String[]{bean});
        var worker = mock(EntityIndexingWorker.class);
        when(command.applicationContext.getBean(EntityIndexingWorker.class)).thenReturn(worker);
        var id = UUID.randomUUID();
        var issue = new ElasticPageResult.Issue(id, "people", ElasticPageResult.Outcome.UNKNOWN, "Read timeout");
        doAnswer(call -> {
            command.entityMonitorService.recordElasticPage(2, "brc", new ElasticPageResult(2, 1, List.of(issue), issue.reason()));
            return null;
        }).when(worker).run();
        when(worker.getExecutionFailure()).thenReturn(issue.reason());
        var error = assertThrows(IllegalStateException.class, () -> command.indexEntities(
                "config", bean, "null", "brc", "null", 2, 2, 0));
        assertTrue(error.getMessage().contains(id.toString()));
        try (var files = Files.list(directory)) {
            var json = new ObjectMapper().readTree(files.findFirst().orElseThrow().toFile()).path("elasticReport");
            assertEquals(2, json.path("page").asInt());
            assertEquals(1, json.path("result").path("unknown").asInt());
            assertEquals(id.toString(), json.path("result").path("issues").get(0).path("uuid").asText());
        }
    }
}
