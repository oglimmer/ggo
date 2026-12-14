package de.oglimmer.ggo.web;

import de.oglimmer.ggo.util.GridGameOneProperties;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AllArgsConstructor
@Controller
public class CreateGameController extends BaseController {

	private final GridGameOneProperties properties;

	@GetMapping("/CreateGame")
	public String show(Model model) {
		model.addAttribute("emailEnabled", !properties.isEmailDisabled());
		addCommonAttributes(model);
		return "createGame";
	}

}