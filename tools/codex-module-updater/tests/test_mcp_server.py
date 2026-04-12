import unittest

from codex_module_updater.mcp_server import create_tools_list


class McpServerTests(unittest.TestCase):
    def test_exposes_status_and_check_tools(self):
        tools = create_tools_list()
        names = {tool["name"] for tool in tools}

        self.assertIn("updater_status", names)
        self.assertIn("updater_check_now", names)


if __name__ == "__main__":
    unittest.main()
