package org.sa.service;

import org.sa.AiClient;
import org.sa.a_config.FilePath;
import org.sa.console.Colors;
import org.sa.console.SimpleColorPrint;
import org.sa.dto.ConceptDTO;
import org.sa.util.StringConsoleUtil;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

public class AiService {
  private final ConceptPicker act;
  private final AiClient evaluatorAi = new AiClient().setModelGpt6Luna();
  private AiClient answersAi = new AiClient().setModelGpt6Luna();
  private final ScoreService scoreService;
  private final NotTodayService notTodayService;

  public AiService(ConceptPicker act, ScoreService scoreService, NotTodayService notTodayService) {
    this.act = act;
    this.scoreService = scoreService;
    this.notTodayService = notTodayService;
  }

  public ConceptDTO evaluateUserExplanationWithAI(ConceptDTO concept, String userInputDefinitionAttempt) throws IOException {

    String instructionToEvaluateUserInput = getIndividualInstructionToEvaluateUserInput(concept, userInputDefinitionAttempt);
    String instructionToEvaluateUserInputForPrinting = "\t\t\t" + instructionToEvaluateUserInput.replace("\n", "\n\t\t\t");
    System.out.println(Colors.RED + "\tTEMP PRINTING INSTRUCTION HERE" + Colors.RESET);
    System.out.println(instructionToEvaluateUserInputForPrinting);
    System.out.println("\n\t" + concept.aiEvaluateInstruction.replace(".", ".\n\t"));

    //AI evaluation
    String answer = evaluatorAi.getAnswer(instructionToEvaluateUserInput) + "\n";

    //get evaluation out of 10
    String evaluationOutOfTenString = extractEvaluationString(answer);
    int evaluationOutOfTen = Integer.parseInt(evaluationOutOfTenString.split("/")[0]);
    if ("".equals(evaluationOutOfTenString)) {
      SimpleColorPrint.red("The AI has not provided the evaluation. Try again. AI answer: \n" + answer);
      return concept;
    }

    StringConsoleUtil.printStringWithFragmentHighlighted(evaluationOutOfTenString, answer, Colors.YELLOW, Colors.RED);

    //memorize answer
    String userAttemptedDefinition = userInputDefinitionAttempt.replace(",", ";");
    String recordLine = String.join(",", concept.key, userAttemptedDefinition, String.valueOf(evaluationOutOfTen), LocalDateTime.now().toString()) + "\n";
    try (BufferedWriter writer = Files.newBufferedWriter(FilePath.ATTEMPTED_ANSWERS, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
      writer.write(recordLine);
    }

    //score, put to "not_today", print default answer
    scoreService.incrementScore(concept, evaluationOutOfTen < 7 ? -1 : evaluationOutOfTen <= 8 ? 1 : evaluationOutOfTen == 9 ? 2 : 4);
    notTodayService.dontLearnThisToday(concept);
    SimpleColorPrint.blueInLine("The default definition: ");
    SimpleColorPrint.normal(concept.definition + "\n");

    return act.pickConceptWithLowestScore();
  }

  private String extractEvaluationString(String s) {
    return Pattern.compile("\\b([0-9]|10)/10\\b").matcher(s).results().map(matchResult -> matchResult.group()).findFirst().orElse("");
  }

  public void askAi(String input) {
    SimpleColorPrint.yellow(answersAi.getAnswer(input) + "\n");
  }

  public static String getIndividualInstructionToEvaluateUserInput(ConceptDTO concept, String input) {
    return
            "User has attempted to describe this key: "
            + "\n\"" + concept.key + "\"\n\n"
            + "User has provided this answer: "
            + "\n\"" + input + "\"\n\n"
            + "Your job is to evaluate user's answer from 0/10 to 10/10. Always use whole points (1/10) never a fraction of them. This is how you should do it: "
            + "\n\"" + concept.aiEvaluateInstruction + "\"\n\n"
            + "Don't be too strict when evaluating. Allow user to use own words and formulations. The point is so the essence of a concept is there\n\n"
            + "Most important keywords in the answer should be spelled correctly\n\n"
            + "Just for the context, the default example of definitions in the system is: "
            + "\n\"" + concept.definition + "\"\n\n\n"
            + "This is what you should output: "
            + "\nFirst line should only be evaluation in this format, nothing extra: \n"
            + "*/10"
            + "\nSecond line: math fomula of how you have added the evaluation points. (Put hhe result of this math formula as the first line)\n"
            + "Then optional part for each element that did not receive maximum score (separated by blank line): mention how to improve this element (super laconic please)";
  }
}
