package com.iohaus.asuka;

import com.iohaus.asuka.agent.AgentTools;
import com.iohaus.asuka.agent.InvestigativeAgent;
import com.iohaus.asuka.agent.RelateContextService;
import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.engine.InterpretationEvaluator;
import com.iohaus.asuka.engine.NextInvestigationRanker;
import com.iohaus.asuka.engine.QuickXplainConflictFinder;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.engine.TransitiveReducer;
import com.iohaus.asuka.io.AsukaFixtureSeeder;
import com.iohaus.asuka.io.HmdpImporter;
import com.iohaus.asuka.io.OxCalCqlExporter;
import com.iohaus.asuka.io.PhaserJsonImporter;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.RelateStore;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class AsukaConfiguration {

    @Bean
    RelateStore relateStore(@Value("${asuka.store.path:./data/excavation-store}") String storePath) {
        return RelateStore.open(Path.of(storePath));
    }

    @Bean
    ExcavationStore excavationStore(RelateStore relateStore, JsonMapper jsonMapper) {
        return new ExcavationStore(relateStore, jsonMapper);
    }

    @Bean
    AnalysisRunStore analysisRunStore(RelateStore relateStore, JsonMapper jsonMapper) {
        return new AnalysisRunStore(relateStore, jsonMapper);
    }

    @Bean
    StnGraphBuilder stnGraphBuilder() {
        return new StnGraphBuilder();
    }

    @Bean
    BellmanFordSolver bellmanFordSolver() {
        return new BellmanFordSolver();
    }

    @Bean
    BoundsComputer boundsComputer() {
        return new BoundsComputer();
    }

    @Bean
    TransitiveReducer transitiveReducer() {
        return new TransitiveReducer();
    }

    @Bean
    QuickXplainConflictFinder quickXplainConflictFinder(BellmanFordSolver solver) {
        return new QuickXplainConflictFinder(solver);
    }

    @Bean
    InterpretationEvaluator interpretationEvaluator(
            StnGraphBuilder graphBuilder,
            BellmanFordSolver solver,
            BoundsComputer boundsComputer,
            QuickXplainConflictFinder conflictFinder) {
        return new InterpretationEvaluator(graphBuilder, solver, boundsComputer, conflictFinder);
    }

    @Bean
    NextInvestigationRanker nextInvestigationRanker(InterpretationEvaluator evaluator) {
        return new NextInvestigationRanker(evaluator);
    }

    @Bean
    ExcavationAnalysis excavationAnalysis(
            ExcavationStore excavationStore,
            AnalysisRunStore analysisRunStore,
            StnGraphBuilder graphBuilder,
            BellmanFordSolver solver,
            BoundsComputer boundsComputer,
            QuickXplainConflictFinder conflictFinder,
            InterpretationEvaluator interpretationEvaluator,
            NextInvestigationRanker investigationRanker) {
        return new ExcavationAnalysis(
                excavationStore,
                analysisRunStore,
                graphBuilder,
                solver,
                boundsComputer,
                conflictFinder,
                interpretationEvaluator,
                investigationRanker);
    }

    @Bean
    PhaserJsonImporter phaserJsonImporter(JsonMapper jsonMapper) {
        return new PhaserJsonImporter(jsonMapper);
    }

    @Bean
    HmdpImporter hmdpImporter(JsonMapper jsonMapper) {
        return new HmdpImporter(jsonMapper);
    }

    @Bean
    AsukaFixtureSeeder asukaFixtureSeeder(
            PhaserJsonImporter phaserJsonImporter,
            ExcavationStore excavationStore,
            AnalysisRunStore analysisRunStore,
            ExcavationAnalysis excavationAnalysis,
            ConfigurableApplicationContext applicationContext,
            @Value("${asuka.seed.fixture:}") String fixturePath,
            @Value("${asuka.seed.exit-after:false}") boolean exitAfter) {
        return new AsukaFixtureSeeder(
                phaserJsonImporter,
                excavationStore,
                analysisRunStore,
                excavationAnalysis,
                applicationContext,
                fixturePath,
                exitAfter);
    }

    @Bean
    OxCalCqlExporter oxCalCqlExporter(TransitiveReducer transitiveReducer) {
        return new OxCalCqlExporter(transitiveReducer);
    }

    @Bean
    RelateContextService relateContextService(
            ExcavationStore excavationStore,
            AnalysisRunStore analysisRunStore,
            ExcavationAnalysis excavationAnalysis) {
        return new RelateContextService(excavationStore, analysisRunStore, excavationAnalysis);
    }

    @Bean
    AgentTools agentTools(
            ExcavationStore excavationStore,
            ExcavationAnalysis excavationAnalysis,
            RelateContextService relateContextService) {
        return new AgentTools(excavationStore, excavationAnalysis, relateContextService);
    }

    @Bean
    InvestigativeAgent investigativeAgent(
            ObjectProvider<ChatModel> chatModelProvider,
            AgentTools agentTools,
            ExcavationStore excavationStore,
            ExcavationAnalysis excavationAnalysis) {
        ChatModel model = chatModelProvider.getIfAvailable();
        Optional<ChatClient> client = model == null
                ? Optional.empty()
                : Optional.of(ChatClient.builder(model).build());
        return new InvestigativeAgent(client, agentTools, excavationStore, excavationAnalysis);
    }
}
